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
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.finance.application.CommissionRateService;
import sn.parkimarket.finance.application.CommissionRateService.Applied;
import sn.parkimarket.finance.domain.CommissionType;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.listing.application.PublicListingService.Fiche;
import sn.parkimarket.listing.application.RentalPolicyService;
import sn.parkimarket.listing.domain.ListingOption;
import sn.parkimarket.listing.domain.PricingUnit;
import sn.parkimarket.listing.domain.RentalTerms;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.PricingException;
import sn.parkimarket.rental.domain.PricingService;
import sn.parkimarket.rental.domain.PricingService.OptionPrice;
import sn.parkimarket.rental.domain.PricingService.Quote;
import sn.parkimarket.rental.domain.PricingService.Tariff;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationOption;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.MaintenanceRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.IdentityService;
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
            LocalDate licenseDate) {

        public NewReservation(
                UUID clientId,
                UUID listingId,
                LocalDateTime start,
                LocalDateTime end,
                boolean withChauffeur,
                List<Integer> optionPositions,
                PaymentMode paymentMode) {
            this(clientId, listingId, start, end, withChauffeur, optionPositions, paymentMode, null, null);
        }
    }

    private final PublicListingService listings;
    private final CommissionRateService rates;
    private final VehicleCalendarLock calendar;
    private final ReservationRepository reservations;
    private final MaintenanceRepository maintenance;
    private final IdentityService identity;
    private final SettingService settings;
    private final Clock clock;

    public Reservation create(NewReservation request) {
        Fiche fiche = listings.byId(request.listingId());
        RentalTerms terms = fiche.view().rental();
        if (terms == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Cette annonce n'est pas une location.");
        }
        var listing = fiche.view().listing();
        var policy = fiche.conditions();

        Instant start = BusinessTime.toInstant(request.start()).truncatedTo(ChronoUnit.MINUTES);
        Instant end = BusinessTime.toInstant(request.end()).truncatedTo(ChronoUnit.MINUTES);
        if (start.isBefore(clock.instant())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PERIOD", "Le début de la location est passé.");
        }

        if (!request.withChauffeur()) {
            checkDriver(request, policy, start, end);
        }
        List<ListingOption> chosen = chosenOptions(listing.getOptions(), request.optionPositions());
        Applied rate = rates.resolve(CommissionType.LOCATION, listing.getParkingId());
        int serviceFeeBp = request.paymentMode() == PaymentMode.ESPECES
                ? 0
                : rates.resolve(CommissionType.SERVICE_FEE, listing.getParkingId())
                        .rateBp();
        Long deposit = terms.getDeposit() != null ? terms.getDeposit() : policy.deposit();
        Quote quote;
        try {
            quote = PricingService.quote(
                    new Tariff(
                            terms.getPricePerDay(),
                            terms.getPricePerWeek(),
                            terms.getPricePerMonth(),
                            terms.getChauffeurPricePerDay(),
                            deposit,
                            terms.getMinDays(),
                            terms.getMaxDays()),
                    start,
                    end,
                    request.withChauffeur(),
                    chosen.stream()
                            .map(option -> new OptionPrice(
                                    option.name(), option.price(), option.pricingUnit() == PricingUnit.PAR_JOUR))
                            .toList(),
                    serviceFeeBp);
        } catch (PricingException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ex.getReason().name(), message(ex.getReason()), ex);
        }

        ReservationStatus initial = initialStatus(request.paymentMode(), policy.autoConfirm());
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
                request.paymentMode(),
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
                options,
                false));
        try {
            return reservations.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException ex) {
            throw overlap();
        }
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
