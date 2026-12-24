package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.FeatureService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.finance.application.CommissionRateService;
import sn.parkimarket.finance.application.CommissionRateService.Applied;
import sn.parkimarket.finance.domain.CommissionType;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.listing.application.PublicListingService.Fiche;
import sn.parkimarket.listing.application.RentalPolicyService;
import sn.parkimarket.listing.domain.ListingOption;
import sn.parkimarket.listing.domain.ListingSeason;
import sn.parkimarket.listing.domain.PricingUnit;
import sn.parkimarket.listing.domain.RentalTerms;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.PricingException;
import sn.parkimarket.rental.domain.PricingService;
import sn.parkimarket.rental.domain.PricingService.OptionPrice;
import sn.parkimarket.rental.domain.PricingService.Quote;
import sn.parkimarket.rental.domain.PricingService.Tariff;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationOption;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.domain.TariffSnapshot;
import sn.parkimarket.rental.infrastructure.MaintenanceRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.IdentityService;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.vehicle.application.VehicleCalendarLock;

/**
 * Création d'une réservation de location (RG-10, RG-11, RG-12, RG-13). Le paiement s'y rattache aux étapes
 * suivantes ; ici, le calendrier : verrou du véhicule, contrôle de la maintenance et des réservations, écriture.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ReservationService {

    public static final String OVERLAP = "RESERVATION_OVERLAP";
    public static final String INVALID_OPTION = "INVALID_OPTION";
    public static final String TOO_MANY_PENDING_PAYMENTS = "TOO_MANY_PENDING_PAYMENTS";
    public static final String DRIVER_INFO_REQUIRED = "DRIVER_INFO_REQUIRED";
    public static final String DRIVER_TOO_YOUNG = "DRIVER_TOO_YOUNG";
    public static final String LICENSE_TOO_RECENT = "LICENSE_TOO_RECENT";
    public static final String LICENSE_EXPIRED = "LICENSE_EXPIRED";
    public static final String CASH_NOT_ACCEPTED = "CASH_NOT_ACCEPTED";
    public static final String CASH_BLOCKED = "CASH_BLOCKED";
    public static final String DEPOSIT_REQUIRED = "DEPOSIT_REQUIRED";
    public static final String MIXED_NOT_AVAILABLE = "MIXED_NOT_AVAILABLE";

    /**
     * @param start heure saisie à Dakar (RG-02)
     * @param optionPositions rangs des options de l'annonce choisies par le client (F-CLI-21)
     */
    public record NewReservation(
            UUID clientId,
            UUID listingId,
            LocalDateTime start,
            LocalDateTime end,
            boolean withChauffeur,
            List<Integer> optionPositions,
            PaymentMode paymentMode,
            LocalDate driverBirthDate,
            LocalDate licenseDate,
            Integer depositPercent,
            Attribution attribution) {

        /** MKT-05, MKT-10 : source et campagne, et accord du client pour la publicité. */
        public record Attribution(String utmSource, String utmCampaign, boolean adsConsent) {}

        NewReservation withMode(PaymentMode mode) {
            return new NewReservation(
                    clientId,
                    listingId,
                    start,
                    end,
                    withChauffeur,
                    optionPositions,
                    mode,
                    driverBirthDate,
                    licenseDate,
                    depositPercent,
                    attribution);
        }

        public NewReservation(
                UUID clientId,
                UUID listingId,
                LocalDateTime start,
                LocalDateTime end,
                boolean withChauffeur,
                List<Integer> optionPositions,
                PaymentMode paymentMode,
                LocalDate driverBirthDate,
                LocalDate licenseDate) {
            this(
                    clientId,
                    listingId,
                    start,
                    end,
                    withChauffeur,
                    optionPositions,
                    paymentMode,
                    driverBirthDate,
                    licenseDate,
                    null,
                    null);
        }

        public NewReservation(
                UUID clientId,
                UUID listingId,
                LocalDateTime start,
                LocalDateTime end,
                boolean withChauffeur,
                List<Integer> optionPositions,
                PaymentMode paymentMode) {
            this(clientId, listingId, start, end, withChauffeur, optionPositions, paymentMode, null, null, null, null);
        }
    }

    private final PublicListingService listings;
    private final CommissionRateService rates;
    private final VehicleCalendarLock calendar;
    private final ReservationRepository reservations;
    private final ReservationNotices notices;
    private final MaintenanceRepository maintenance;
    private final IdentityService identity;
    private final SettingService settings;
    private final FeatureService features;
    private final ParkingAccess parkings;
    private final sn.parkimarket.finance.application.CashBlockService cashBlocks;
    private final PaymentService payments;
    private final UserService users;
    private final ReservationDeadlines deadlines;
    private final CancellationScales cancellationScales;
    private final Clock clock;

    public Reservation create(NewReservation request) {
        return create(request, false);
    }

    /**
     * F-PRO-35 : réservation créée au guichet pour un client présent. Elle est confirmée d'office, payée sur place
     * (paiement direct, la commission est due comme pour toute réservation) ; l'établissement a vu le client, donc ni
     * l'acompte exigé en ligne ni les dates de naissance et de permis ne bloquent. Le début est ramené à maintenant.
     */
    public Reservation createAtCounter(NewReservation request, UUID staffId) {
        Reservation reservation = create(request, true);
        reservation.createdAtCounter(staffId);
        return reservation;
    }

    private Reservation create(NewReservation request, boolean counter) {
        Fiche fiche = listings.byId(request.listingId());
        RentalTerms terms = fiche.view().rental();
        if (terms == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Cette annonce n'est pas une location.");
        }
        var listing = fiche.view().listing();
        var policy = fiche.conditions();

        Instant requested = BusinessTime.toInstant(request.start()).truncatedTo(ChronoUnit.MINUTES);
        Instant start = counter && requested.isBefore(clock.instant())
                ? clock.instant().truncatedTo(ChronoUnit.MINUTES)
                : requested;
        Instant end = BusinessTime.toInstant(request.end()).truncatedTo(ChronoUnit.MINUTES);
        if (start.isBefore(clock.instant()) && !counter) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PERIOD", "Le début de la location est passé.");
        }

        if (!request.withChauffeur() && !counter) {
            checkDriver(request, policy, start, end);
        }
        List<ListingOption> chosen = chosenOptions(listing.getOptions(), request.optionPositions());
        PaymentMode mode = counter ? PaymentMode.ESPECES : chooseMode(request, listing.getParkingId(), policy);
        if (counter) {
            requireCashOpen(listing.getParkingId(), true);
        }
        Applied rate = rates.resolve(CommissionType.LOCATION, listing.getParkingId());
        int serviceFeeBp = mode == PaymentMode.ESPECES
                ? 0
                : rates.resolve(CommissionType.SERVICE_FEE, listing.getParkingId())
                        .rateBp();
        Long deposit = terms.getDeposit() != null ? terms.getDeposit() : policy.deposit();
        Quote quote =
                price(terms, listing.getSeasons(), deposit, start, end, request.withChauffeur(), chosen, serviceFeeBp);

        ReservationStatus initial = initialStatus(mode, policy.autoConfirm() || counter);
        long onlineAmount = onlineAmount(mode, quote, depositPercent(request, mode, listing.getParkingId(), policy));
        Instant now = clock.instant();
        Instant confirmationDeadline =
                initial == ReservationStatus.EN_ATTENTE_CONFIRMATION ? deadlines.confirmation(now, start) : null;
        Instant paymentExpiresAt = null;
        if (initial == ReservationStatus.EN_ATTENTE_PAIEMENT) {
            paymentExpiresAt = checkPendingLimit(request.clientId());
        }
        int margin = policy.preparationMarginMinutes();
        Instant blockedUntil = end.plusSeconds(margin * 60L);
        // RG-10 : verrou du véhicule, puis l'autre table, puis écriture. La contrainte reste le dernier rempart.
        calendar.lock(listing.getVehicleId());
        if (maintenance.overlaps(listing.getVehicleId(), start, blockedUntil)
                || !reservations
                        .blockingReferences(
                                listing.getVehicleId(), start, blockedUntil, ReservationStatus.blockingNames())
                        .isEmpty()) {
            throw overlap();
        }

        List<ReservationOption> options = new ArrayList<>();
        for (int i = 0; i < chosen.size(); i++) {
            options.add(new ReservationOption(
                    chosen.get(i).name(),
                    chosen.get(i).price(),
                    quote.options().get(i).amount()));
        }
        Reservation reservation = new Reservation(new Reservation.Draft(
                reference(),
                request.clientId(),
                listing.getId(),
                listing.getVehicleId(),
                listing.getParkingId(),
                start,
                end,
                margin,
                quote.days(),
                request.withChauffeur(),
                initial,
                mode,
                quote.rentalAmount() - quote.discountAmount(),
                quote.chauffeurAmount(),
                quote.optionsAmount(),
                quote.discountAmount(),
                quote.serviceFee(),
                quote.totalAmount(),
                quote.deposit(),
                rate.id(),
                rate.rateBp(),
                paymentExpiresAt,
                onlineAmount,
                confirmationDeadline,
                options,
                false));
        reservation.freezeCancellation(cancellationScales.current(listing.getParkingId()));
        reservation.freezeConfirmation(policy.autoConfirm() || counter);
        reservation.freezeReturnTerms(
                quote.pricePerDay(), policy.kmIncludedPerDay(), policy.extraKmPrice(), policy.fuelPricePerEighth());
        // Tarif figé : ni un changement de prix ni une nouvelle saison ne touche cette réservation (F-PRO-23,
        // F-CLI-27).
        reservation.freezeTariff(TariffSnapshot.of(
                        terms,
                        pricingSeasons(listing.getSeasons()),
                        chosen.stream()
                                .map(option -> new TariffSnapshot.OptionSnapshot(
                                        option.name(), option.price(), option.pricingUnit() == PricingUnit.PAR_JOUR))
                                .toList())
                .toJson());
        deadlines.confirmed(reservation);
        if (request.attribution() != null) {
            reservation.attribution(
                    request.attribution().utmSource(),
                    request.attribution().utmCampaign(),
                    request.attribution().adsConsent());
        }
        try {
            reservation = reservations.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException ex) {
            throw overlap();
        }
        if (mode != PaymentMode.EN_LIGNE) {
            // 8.4, étape 1 : le paiement direct attendu à l'établissement ; en mode mixte, le solde.
            payments.requestCash(
                    TransactionType.LOCATION,
                    reservation.getId(),
                    reservation.getClientId(),
                    reservation.getParkingId(),
                    mode == PaymentMode.MIXTE ? PaymentPurpose.SOLDE : PaymentPurpose.TOTAL,
                    reservation.getTotalAmount() - onlineAmount);
        }
        if (!counter) {
            notices.received(reservation);
        }
        return reservation;
    }

    /**
     * Le choix du mode, pas la réservation, dépend des modules : en ligne exige payment.secure, direct et mixte exigent
     * payment.direct, et le paiement direct n'est proposé que si l'établissement l'accepte (8.1, 9.7).
     */
    private Quote price(
            RentalTerms terms,
            List<ListingSeason> seasons,
            Long deposit,
            Instant start,
            Instant end,
            boolean withChauffeur,
            List<ListingOption> chosen,
            int serviceFeeBp) {
        try {
            return PricingService.quote(
                    new Tariff(
                            terms.getPricePerDay(),
                            terms.getPricePerWeek(),
                            terms.getPricePerMonth(),
                            terms.getChauffeurPricePerDay(),
                            deposit,
                            terms.getMinDays(),
                            terms.getMaxDays(),
                            pricingSeasons(seasons)),
                    start,
                    end,
                    withChauffeur,
                    chosen.stream()
                            .map(option -> new OptionPrice(
                                    option.name(), option.price(), option.pricingUnit() == PricingUnit.PAR_JOUR))
                            .toList(),
                    serviceFeeBp);
        } catch (PricingException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ex.getReason().name(), message(ex.getReason()), ex);
        }
    }

    private static List<PricingService.Season> pricingSeasons(List<ListingSeason> seasons) {
        return seasons.stream()
                .map(season -> new PricingService.Season(season.startsOn(), season.endsOn(), season.pricePerDay()))
                .toList();
    }

    /** Un mode de paiement proposé, avec ce qu'il faut payer en ligne maintenant (F-CLI-23, 8.1). */
    public record ModeOffer(PaymentMode mode, long serviceFee, long onlineAmount, int depositPercent) {}

    /** Le récapitulatif avant de réserver : le prix exact et les modes de paiement ouverts à ce client. */
    public record Preview(Quote quote, List<ModeOffer> modes) {}

    /**
     * F-CLI-22, F-CLI-23 : le prix et les modes ouverts, sans rien enregistrer. Un mode refusé pour ce client
     * (module fermé, espèces non acceptées, acompte exigé…) n'est simplement pas proposé.
     */
    @Transactional(readOnly = true)
    public Preview preview(NewReservation request) {
        Fiche fiche = listings.byId(request.listingId());
        RentalTerms terms = fiche.view().rental();
        if (terms == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Cette annonce n'est pas une location.");
        }
        var listing = fiche.view().listing();
        var policy = fiche.conditions();
        Instant start = BusinessTime.toInstant(request.start()).truncatedTo(ChronoUnit.MINUTES);
        Instant end = BusinessTime.toInstant(request.end()).truncatedTo(ChronoUnit.MINUTES);
        List<ListingOption> chosen = chosenOptions(listing.getOptions(), request.optionPositions());
        Long deposit = terms.getDeposit() != null ? terms.getDeposit() : policy.deposit();
        Quote base = null;
        List<ModeOffer> offers = new ArrayList<>();
        for (PaymentMode mode : PaymentMode.values()) {
            NewReservation asked = request.withMode(mode);
            try {
                chooseMode(asked, listing.getParkingId(), policy);
            } catch (ApiException refused) {
                continue;
            }
            int serviceFeeBp = mode == PaymentMode.ESPECES
                    ? 0
                    : rates.resolve(CommissionType.SERVICE_FEE, listing.getParkingId())
                            .rateBp();
            Quote quote = price(
                    terms, listing.getSeasons(), deposit, start, end, request.withChauffeur(), chosen, serviceFeeBp);
            int percent = depositPercent(asked, mode, listing.getParkingId(), policy);
            offers.add(new ModeOffer(mode, quote.serviceFee(), onlineAmount(mode, quote, percent), percent));
            if (base == null || mode == PaymentMode.EN_LIGNE) {
                base = quote;
            }
        }
        if (base == null) {
            base = price(terms, listing.getSeasons(), deposit, start, end, request.withChauffeur(), chosen, 0);
        }
        return new Preview(base, offers);
    }

    private PaymentMode chooseMode(NewReservation request, UUID parkingId, RentalPolicyService.Terms policy) {
        PaymentMode mode = request.paymentMode();
        if (mode == null) {
            mode = features.isEnabled(Feature.PAYMENT_SECURE) ? PaymentMode.EN_LIGNE : PaymentMode.ESPECES;
        }
        boolean online = mode != PaymentMode.ESPECES;
        boolean direct = mode != PaymentMode.EN_LIGNE;
        if (online && !features.isEnabled(Feature.PAYMENT_SECURE)
                || direct && !features.isEnabled(Feature.PAYMENT_DIRECT)) {
            throw new ApiException(
                    HttpStatus.NOT_FOUND, "FEATURE_DISABLED", "Ce mode de paiement n'est pas disponible.");
        }
        if (direct && !parkings.info(parkingId).acceptsCash()) {
            throw new ApiException(
                    HttpStatus.CONFLICT, CASH_NOT_ACCEPTED, "Cet établissement n'accepte pas le paiement direct.");
        }
        requireCashOpen(parkingId, direct);
        int required = requiredDepositPercent(request.clientId(), policy);
        if (mode == PaymentMode.ESPECES && required > 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    DEPOSIT_REQUIRED,
                    "Un acompte de " + required + " % est exigé : choisissez le mode mixte.");
        }
        if (mode == PaymentMode.MIXTE && required == 0) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    MIXED_NOT_AVAILABLE,
                    "Le mode mixte n'est proposé que lorsqu'un acompte est exigé.");
        }
        return mode;
    }

    /** F-ADM-35 : un établissement en retard de règlement ne prend plus de nouvelle réservation en direct. */
    private void requireCashOpen(UUID parkingId, boolean direct) {
        if (direct && cashBlocks.isBlocked(parkingId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    CASH_BLOCKED,
                    "Le paiement direct est coupé pour cet établissement jusqu'au règlement de ses commissions.");
        }
    }

    /** Acompte minimal d'un paiement direct : celui de l'établissement, ou celui d'un client déjà absent (8.4). */
    private int requiredDepositPercent(UUID clientId, RentalPolicyService.Terms policy) {
        int fromNoShows = users.noShowCount(clientId) >= settings.getInt("payment.no_show_limit")
                ? settings.getInt("payment.no_show_min_deposit_percent")
                : 0;
        return Math.max(policy.directDepositPercent(), fromNoShows);
    }

    private int depositPercent(
            NewReservation request, PaymentMode mode, UUID parkingId, RentalPolicyService.Terms policy) {
        if (mode != PaymentMode.MIXTE) {
            return 0;
        }
        // Le client ne choisit pas : l'acompte est le minimum exigé (établissement, ou client absent deux fois).
        return requiredDepositPercent(request.clientId(), policy);
    }

    /** Le total en ligne ; en mode mixte, l'acompte sur la base de commission plus les frais de service ; sinon rien. */
    private static long onlineAmount(PaymentMode mode, Quote quote, int percent) {
        return switch (mode) {
            case EN_LIGNE -> quote.totalAmount();
            case ESPECES -> 0;
            case MIXTE -> Math.max(1, (quote.totalAmount() - quote.serviceFee()) * percent / 100) + quote.serviceFee();
        };
    }

    /** Au plus N réservations en attente de paiement par client, contre le blocage abusif des calendriers. */
    private Instant checkPendingLimit(UUID clientId) {
        reservations.lockKey("pending-payments:" + clientId);
        Instant now = clock.instant();
        if (reservations.countAwaitingPayment(clientId, now) >= settings.getInt("payment.max_pending_per_client")) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    TOO_MANY_PENDING_PAYMENTS,
                    "Vous avez trop de réservations en attente de paiement. Payez-en une ou attendez son expiration.");
        }
        return now.plus(java.time.Duration.ofMinutes(settings.getInt("payment.expiry_minutes")));
    }

    /** F-CLI-27 : mes réservations, les plus récentes d'abord. */
    @Transactional(readOnly = true)
    public List<Reservation> mine(UUID clientId) {
        return reservations.findTop50ByClientIdOrderByCreatedAtDesc(clientId);
    }

    /** Titre de l'annonce, pour les listes. */
    @Transactional(readOnly = true)
    public String titleOf(UUID listingId) {
        return listings.byId(listingId).view().listing().getTitle();
    }

    /** Réservation citée par un message (F-CLI-52) : qui, où, laquelle. */
    public record Context(UUID id, UUID clientId, UUID parkingId, String reference) {}

    @Transactional(readOnly = true)
    public Context contextOf(UUID id) {
        return reservations
                .findById(id)
                .map(found ->
                        new Context(found.getId(), found.getClientId(), found.getParkingId(), found.getReference()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Introuvable."));
    }

    @Transactional(readOnly = true)
    public java.util.Map<UUID, String> references(java.util.Collection<UUID> ids) {
        return reservations.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(Reservation::getId, Reservation::getReference));
    }

    @Transactional(readOnly = true)
    public Reservation own(UUID clientId, UUID id) {
        Reservation reservation = reservations
                .findById(id)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Introuvable."));
        // Les options sont lues ici, dans la transaction : la réponse les montre une fois la session fermée.
        reservation.getOptions().size();
        return reservation;
    }

    /**
     * RG-14 : sans chauffeur, âge et ancienneté du permis, d'après les dates demandées dans le parcours. Les pièces ne
     * bloquent pas la réservation (elles se valident avant la remise), mais un permis déposé et expiré avant la fin
     * de la location est refusé.
     */
    private void checkDriver(NewReservation request, RentalPolicyService.Terms policy, Instant start, Instant end) {
        identity.saveDriver(request.clientId(), request.driverBirthDate(), request.licenseDate());
        IdentityService.Driver driver = identity.driver(request.clientId());
        if (driver.birthDate() == null || driver.licenseDate() == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    DRIVER_INFO_REQUIRED,
                    "Indiquez votre date de naissance et la date de votre permis.");
        }
        LocalDate startDay = BusinessTime.toLocal(start).toLocalDate();
        LocalDate endDay = BusinessTime.toLocal(end).toLocalDate();
        if (Period.between(driver.birthDate(), startDay).getYears() < policy.minDriverAge()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    DRIVER_TOO_YOUNG,
                    "L'âge minimum du conducteur est de " + policy.minDriverAge() + " ans.");
        }
        if (Period.between(driver.licenseDate(), startDay).getYears() < policy.minLicenseYears()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    LICENSE_TOO_RECENT,
                    "Le permis doit avoir au moins " + policy.minLicenseYears() + " ans.");
        }
        if (identity.licenseExpiresBefore(request.clientId(), endDay)) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, LICENSE_EXPIRED, "Votre permis expire avant la fin de la location.");
        }
    }

    /** Section 9.6 : en ligne ou acompte, le paiement d'abord ; en direct, la confirmation du parking ou aucune. */
    static ReservationStatus initialStatus(PaymentMode mode, boolean autoConfirm) {
        if (mode != PaymentMode.ESPECES) {
            return ReservationStatus.EN_ATTENTE_PAIEMENT;
        }
        return autoConfirm ? ReservationStatus.CONFIRMEE : ReservationStatus.EN_ATTENTE_CONFIRMATION;
    }

    private String reference() {
        return "RES-%d-%06d".formatted(BusinessTime.toLocal(clock.instant()).getYear(), reservations.nextNumber());
    }

    private static List<ListingOption> chosenOptions(List<ListingOption> available, List<Integer> positions) {
        List<ListingOption> chosen = new ArrayList<>();
        for (Integer position : positions == null
                ? List.<Integer>of()
                : positions.stream().distinct().toList()) {
            if (position == null || position < 0 || position >= available.size()) {
                throw new ApiException(HttpStatus.BAD_REQUEST, INVALID_OPTION, "Option inconnue.");
            }
            chosen.add(available.get(position));
        }
        return chosen;
    }

    private static String message(PricingException.Reason reason) {
        return switch (reason) {
            case INVALID_PERIOD -> "La fin de la location doit suivre son début.";
            case BELOW_MIN_DAYS -> "La durée est inférieure au minimum de l'annonce.";
            case ABOVE_MAX_DAYS -> "La durée dépasse le maximum de l'annonce.";
            case CHAUFFEUR_UNAVAILABLE -> "Cette annonce ne propose pas de chauffeur.";
        };
    }

    private static ApiException overlap() {
        return new ApiException(HttpStatus.CONFLICT, OVERLAP, "Ces dates ne sont plus disponibles pour ce véhicule.");
    }
}
