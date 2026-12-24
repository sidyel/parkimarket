package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.finance.application.CashBlockService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.PricingException;
import sn.parkimarket.rental.domain.PricingService;
import sn.parkimarket.rental.domain.PricingService.Tariff;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationExtension;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.domain.TariffSnapshot;
import sn.parkimarket.rental.infrastructure.MaintenanceRepository;
import sn.parkimarket.rental.infrastructure.ReservationExtensionRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.IdentityService;
import sn.parkimarket.vehicle.application.VehicleCalendarLock;

/**
 * F-CLI-27 : prolongation d'une location en cours. Le client demande une nouvelle date de fin ; rien n'est bloqué avant
 * la réponse. À l'acceptation, le calendrier est contrôlé de nouveau (marge comprise) puis bloqué. Le supplément est le
 * prix de la durée totale moins le prix déjà fixé, jamais négatif, au tarif et au taux figés sur la réservation.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ReservationExtensionService {

    public static final String NOT_ALLOWED = "EXTENSION_NOT_ALLOWED";
    public static final String ALREADY_PENDING = "EXTENSION_PENDING";
    public static final String NOT_OPEN = "EXTENSION_NOT_OPEN";

    private static final int BATCH = 200;

    private final ReservationRepository reservations;
    private final ReservationExtensionRepository extensions;
    private final MaintenanceRepository maintenance;
    private final VehicleCalendarLock calendar;
    private final PublicListingService listings;
    private final IdentityService identity;
    private final CashBlockService cashBlocks;
    private final PaymentService payments;
    private final ParkingAccess parkings;
    private final ExtensionEffects effects;
    private final ReservationNotices notices;
    private final SettingService settings;
    private final Clock clock;

    /** Ce que coûterait la prolongation, avant toute demande. */
    public record Estimate(
            Instant previousEnd,
            Instant newEnd,
            int days,
            long supplement,
            long commission,
            int rateBp,
            boolean online) {}

    /** F-CLI-27 : le prix de la prolongation, sans rien demander. */
    @Transactional(readOnly = true)
    public Estimate quote(UUID clientId, UUID reservationId, LocalDateTime end) {
        Reservation reservation = clientReservation(clientId, reservationId, false);
        return estimate(reservation, BusinessTime.toInstant(end));
    }

    /** F-CLI-27 : une demande à la fois, pendant la location et avant la fin prévue. */
    public ReservationExtension request(UUID clientId, UUID reservationId, LocalDateTime end) {
        Reservation reservation = clientReservation(clientId, reservationId, true);
        Instant now = clock.instant();
        if (extensions.lockOpen(reservationId).isPresent()) {
            throw new ApiException(
                    HttpStatus.CONFLICT, ALREADY_PENDING, "Une demande de prolongation est déjà en cours.");
        }
        Estimate estimate = estimate(reservation, BusinessTime.toInstant(end));
        // « Si le véhicule est libre » : contrôle d'information ; le blocage n'a lieu qu'à l'acceptation.
        requireFree(reservation, estimate.newEnd());
        Instant answerBy = now.plus(Duration.ofHours(settings.getInt("rental.extension_answer_hours")));
        if (reservation.getEndAt().isBefore(answerBy)) {
            answerBy = reservation.getEndAt();
        }
        ReservationExtension extension = new ReservationExtension(
                reservationId,
                reservation.getEndAt(),
                estimate.newEnd(),
                estimate.days(),
                estimate.supplement(),
                estimate.commission(),
                estimate.rateBp(),
                estimate.online(),
                answerBy);
        try {
            extension = extensions.saveAndFlush(extension);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT, ALREADY_PENDING, "Une demande de prolongation est déjà en cours.", ex);
        }
        notices.extensionRequested(reservation, extension);
        return extension;
    }

    /** F-CLI-27 : l'établissement accepte. Le calendrier est contrôlé de nouveau, puis bloqué. */
    public ReservationExtension accept(UUID ownerId, UUID reservationId) {
        Reservation reservation = staffReservation(ownerId, reservationId);
        ReservationExtension extension = openRequest(reservationId);
        Instant now = clock.instant();
        if (extension.getStatus() != sn.parkimarket.rental.domain.ExtensionStatus.DEMANDEE
                || reservation.getStatus() != ReservationStatus.EN_COURS
                || !now.isBefore(reservation.getEndAt())
                || now.isAfter(extension.getAnswerBy())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_OPEN, "Cette demande de prolongation n'attend plus de réponse.");
        }
        requireFree(reservation, extension.getRequestedEndAt());
        Instant paymentDeadline = now.plus(Duration.ofMinutes(settings.getInt("payment.expiry_minutes")));
        boolean toPay = extension.accept(now, paymentDeadline);
        try {
            if (toPay) {
                // Bloquée, mais pas encore payée : la fin ne vaut qu'une fois payée (le total ne change pas).
                reservation.holdExtensionEnd(extension.getRequestedEndAt());
            } else {
                effects.apply(reservation, extension);
                if (!extension.isOnline() && extension.getSupplement() > 0) {
                    payments.addCashDue(
                            TransactionType.LOCATION,
                            reservation.getId(),
                            reservation.getClientId(),
                            reservation.getParkingId(),
                            extension.getSupplement());
                }
            }
            reservations.saveAndFlush(reservation);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    ReservationService.OVERLAP,
                    "Ces dates ne sont plus disponibles pour ce véhicule.",
                    ex);
        }
        notices.extensionAnswered(reservation, extension);
        return extension;
    }

    /** F-CLI-27 : l'établissement refuse ; la date de fin ne change pas. */
    public ReservationExtension refuse(UUID ownerId, UUID reservationId) {
        Reservation reservation = staffReservation(ownerId, reservationId);
        ReservationExtension extension = openRequest(reservationId);
        if (extension.getStatus() != sn.parkimarket.rental.domain.ExtensionStatus.DEMANDEE) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_OPEN, "Cette demande de prolongation n'attend plus de réponse.");
        }
        extension.refuse(clock.instant());
        notices.extensionAnswered(reservation, extension);
        return extension;
    }

    /** La dernière demande, pour l'écran du client ou de l'établissement. */
    @Transactional(readOnly = true)
    public Optional<ReservationExtension> latest(UUID reservationId) {
        return extensions.findFirstByReservationIdOrderByCreatedAtDesc(reservationId);
    }

    @Transactional(readOnly = true)
    public Optional<ReservationExtension> latestForClient(UUID clientId, UUID reservationId) {
        clientReservation(clientId, reservationId, false);
        return latest(reservationId);
    }

    @Transactional(readOnly = true)
    public Optional<ReservationExtension> latestForStaff(UUID ownerId, UUID reservationId) {
        Reservation reservation = reservations
                .findById(reservationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        parkings.require(ownerId, reservation.getParkingId(), false);
        return latest(reservationId);
    }

    /** F-CLI-27 : sans réponse dans les 12 h (ou avant la fin de la location), la demande expire. */
    public int expireUnanswered() {
        int expired = 0;
        for (ReservationExtension due : extensions.dueForAnswer(clock.instant(), PageRequest.of(0, BATCH))) {
            Reservation reservation =
                    reservations.lockById(due.getReservationId()).orElseThrow();
            ReservationExtension extension =
                    extensions.lockOpen(due.getReservationId()).orElse(null);
            if (extension == null || extension.getStatus() != sn.parkimarket.rental.domain.ExtensionStatus.DEMANDEE) {
                continue;
            }
            extension.expireUnanswered(clock.instant());
            notices.extensionAnswered(reservation, extension);
            expired++;
        }
        return expired;
    }

    /** F-CLI-27 : supplément en ligne non payé dans le délai, l'ancienne date de fin revient. */
    public int expireUnpaid() {
        int expired = 0;
        for (ReservationExtension due : extensions.dueForPayment(clock.instant(), PageRequest.of(0, BATCH))) {
            Reservation reservation =
                    reservations.lockById(due.getReservationId()).orElseThrow();
            ReservationExtension extension =
                    extensions.lockOpen(due.getReservationId()).orElse(null);
            if (extension == null || extension.getStatus() != sn.parkimarket.rental.domain.ExtensionStatus.A_PAYER) {
                continue;
            }
            extension.unpaid(clock.instant());
            reservation.restoreEnd(extension.getPreviousEndAt());
            payments.cancelPending(TransactionType.LOCATION, reservation.getId());
            notices.extensionAnswered(reservation, extension);
            expired++;
        }
        if (expired > 0) {
            log.info("{} prolongation(s) non payée(s) annulée(s)", expired);
        }
        return expired;
    }

    /**
     * Prix de la nouvelle durée au tarif figé de la réservation, moins ce qui est déjà fixé ; jamais négatif. La
     * commission est celle du taux figé. Les contrôles : location en cours, avant la fin prévue, durée maximale de
     * l'annonce, validité du permis jusqu'à la nouvelle fin.
     */
    private Estimate estimate(Reservation reservation, Instant requestedEnd) {
        Instant now = clock.instant();
        if (reservation.getStatus() != ReservationStatus.EN_COURS || !now.isBefore(reservation.getEndAt())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    NOT_ALLOWED,
                    "La prolongation se demande pendant la location, avant la fin prévue.");
        }
        Instant newEnd = requestedEnd.truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
        if (!newEnd.isAfter(reservation.getEndAt())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "INVALID_PERIOD", "La nouvelle fin doit être après la fin prévue.");
        }
        if (!reservation.isWithChauffeur()
                && !reservation.isCreatedByCounter()
                && identity.licenseExpiresBefore(
                        reservation.getClientId(), BusinessTime.toLocal(newEnd).toLocalDate())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ReservationService.LICENSE_EXPIRED,
                    "Votre permis expire avant la fin de la location.");
        }
        int maxDays = listings.byId(reservation.getListingId()).view().rental().getMaxDays();
        PricingService.Quote quote;
        try {
            quote = PricingService.quote(
                    tariff(reservation, maxDays),
                    reservation.getStartAt(),
                    newEnd,
                    reservation.isWithChauffeur(),
                    options(reservation),
                    0);
        } catch (PricingException ex) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ex.getReason().name(), "Cette durée dépasse celle permise.", ex);
        }
        long supplement = Math.max(0, quote.commissionBase() - reservation.commissionBase());
        // Le supplément se paie en ligne pour une réservation en ligne, ou si l'encaissement direct est bloqué.
        boolean online = supplement > 0
                && (reservation.getPaymentMode() == PaymentMode.EN_LIGNE
                        || cashBlocks.isBlocked(reservation.getParkingId()));
        return new Estimate(
                reservation.getEndAt(),
                newEnd,
                Math.max(quote.days(), reservation.getDays()),
                supplement,
                CommissionCalculator.commission(supplement, reservation.getCommissionRateBp(), null),
                reservation.getCommissionRateBp(),
                online);
    }

    private static Tariff tariff(Reservation reservation, int maxDays) {
        if (reservation.getTariffSnapshot() != null) {
            return TariffSnapshot.fromJson(reservation.getTariffSnapshot()).toTariff(null, 1, maxDays);
        }
        if (reservation.getDailyPrice() == null) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_ALLOWED, "Cette réservation ne peut pas être prolongée en ligne.");
        }
        // Réservation d'avant les tarifs figés : seul le prix par jour est connu.
        return new Tariff(reservation.getDailyPrice(), null, null, null, null, 1, maxDays);
    }

    private static List<PricingService.OptionPrice> options(Reservation reservation) {
        return reservation.getTariffSnapshot() == null
                ? List.of()
                : TariffSnapshot.fromJson(reservation.getTariffSnapshot()).optionPrices();
    }

    /** RG-10, RG-11 : le véhicule est libre de la fin actuelle (marge comprise) à la nouvelle fin (marge comprise). */
    private void requireFree(Reservation reservation, Instant newEnd) {
        calendar.lock(reservation.getVehicleId());
        Instant from = reservation.blockedUntil();
        Instant until = newEnd.plusSeconds(reservation.getPreparationMarginMinutes() * 60L);
        if (maintenance.overlaps(reservation.getVehicleId(), from, until)
                || !reservations
                        .blockingReferences(reservation.getVehicleId(), from, until, ReservationStatus.blockingNames())
                        .isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    ReservationService.OVERLAP,
                    "Ces dates ne sont plus disponibles pour ce véhicule.");
        }
    }

    private ReservationExtension openRequest(UUID reservationId) {
        return extensions
                .lockOpen(reservationId)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Aucune demande de prolongation en cours."));
    }

    private Reservation clientReservation(UUID clientId, UUID reservationId, boolean lock) {
        Optional<Reservation> found =
                lock ? reservations.lockById(reservationId) : reservations.findById(reservationId);
        return found.filter(reservation -> reservation.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    private Reservation staffReservation(UUID ownerId, UUID reservationId) {
        Reservation reservation = reservations
                .lockById(reservationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        parkings.require(ownerId, reservation.getParkingId(), true);
        return reservation;
    }
}
