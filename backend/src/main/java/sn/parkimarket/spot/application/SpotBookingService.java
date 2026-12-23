package sn.parkimarket.spot.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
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
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.finance.application.CashBlockService;
import sn.parkimarket.finance.application.CommissionRateService;
import sn.parkimarket.finance.domain.CommissionType;
import sn.parkimarket.listing.application.RentalPolicyService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.domain.SpotSubscription;
import sn.parkimarket.spot.domain.SpotUnit;
import sn.parkimarket.spot.infrastructure.ParkingSpotRepository;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/**
 * F-CLI-41 : réserver une place à l'heure, au jour ou au mois. Mêmes chemins de paiement qu'une location (en ligne,
 * direct, mixte), même taux de commission « location de place » figé à la création, même protection contre les
 * doubles réservations (verrou de la place, puis contrainte d'exclusion PostgreSQL, erreur RESERVATION_OVERLAP).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotBookingService {

    public static final String OVERLAP = "RESERVATION_OVERLAP";
    public static final String SPOT_UNAVAILABLE = "SPOT_UNAVAILABLE";
    public static final String UNIT_NOT_AVAILABLE = "UNIT_NOT_AVAILABLE";
    public static final String PLATE_REQUIRED = "PLATE_REQUIRED";
    public static final String CASH_NOT_ACCEPTED = "CASH_NOT_ACCEPTED";
    public static final String CASH_BLOCKED = "CASH_BLOCKED";
    public static final String DEPOSIT_REQUIRED = "DEPOSIT_REQUIRED";
    public static final String MIXED_NOT_AVAILABLE = "MIXED_NOT_AVAILABLE";
    public static final String TOO_MANY_PENDING_PAYMENTS = "TOO_MANY_PENDING_PAYMENTS";

    /** Obligatoires : la place, l'unité, la durée, le début et l'immatriculation (F-CLI-41). */
    public record NewBooking(
            UUID clientId,
            UUID spotId,
            SpotUnit unit,
            int quantity,
            LocalDateTime start,
            String plateNumber,
            PaymentMode paymentMode) {}

    private final SpotBookingRepository bookings;
    private final ParkingSpotRepository spots;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final CommissionRateService rates;
    private final RentalPolicyService policies;
    private final CashBlockService cashBlocks;
    private final FeatureService features;
    private final SettingService settings;
    private final SpotCancellationTerms cancellationTerms;
    private final SpotNotices notices;
    private final Clock clock;

    /** Une réservation ordinaire. */
    public SpotBooking book(NewBooking request) {
        Instant start = BusinessTime.toInstant(request.start()).truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
        if (start.isBefore(clock.instant().minus(Duration.ofMinutes(5)))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PERIOD", "Le début de la réservation est passé.");
        }
        return create(request, start, null, true);
    }

    /**
     * Réservation créée pour un abonnement : le premier mois, ou un renouvellement. Un renouvellement attend toujours
     * son paiement jusqu'à la fin du mois en cours (F-CLI-42), et ne compte pas dans la limite de paiements en attente.
     */
    SpotBooking bookForSubscription(SpotSubscription subscription, Instant start, PaymentMode mode, boolean renewal) {
        var request = new NewBooking(
                subscription.getClientId(),
                subscription.getSpotId(),
                SpotUnit.MOIS,
                1,
                BusinessTime.toLocal(start),
                subscription.getPlateNumber(),
                mode);
        return create(request, start, subscription.getId(), !renewal);
    }

    private SpotBooking create(NewBooking request, Instant start, UUID subscriptionId, boolean fresh) {
        String plate = plate(request.plateNumber());
        ParkingSpot spot = spots.lockById(request.spotId())
                .filter(found -> found.getDeletedAt() == null)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (spot.isOutOfService()) {
            throw new ApiException(HttpStatus.CONFLICT, SPOT_UNAVAILABLE, "Cette place n'est pas disponible.");
        }
        if (request.quantity() < 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PERIOD", "La durée doit être d'au moins 1.");
        }
        long unitPrice = unitPrice(spot, request.unit());
        Instant end = end(start, request.unit(), request.quantity());
        long total = unitPrice * request.quantity();
        UUID parkingId = spot.getParkingId();

        PaymentMode mode =
                chooseMode(request.paymentMode(), request.clientId(), parkingId, subscriptionId != null && !fresh);
        int percent = mode == PaymentMode.MIXTE ? policies.of(parkingId).directDepositPercent() : 0;
        long online = switch (mode) {
            case EN_LIGNE -> total;
            case ESPECES -> 0;
            case MIXTE -> total * percent / 100;
        };
        boolean awaitingPayment = mode != PaymentMode.ESPECES || !fresh;
        Instant paymentExpiresAt = null;
        if (awaitingPayment) {
            paymentExpiresAt = fresh ? pendingLimit(request.clientId()) : start;
        }
        if (!bookings.blockingReferences(spot.getId(), start, end, SpotBookingStatus.blockingNames())
                .isEmpty()) {
            throw overlap();
        }
        var rate = rates.resolve(CommissionType.PLACE, parkingId);
        var terms = request.unit() == SpotUnit.MOIS ? cancellationTerms.current() : null;
        SpotBooking booking = new SpotBooking(new SpotBooking.Draft(
                reference(),
                request.clientId(),
                spot.getId(),
                parkingId,
                subscriptionId,
                plate,
                request.unit(),
                request.quantity(),
                start,
                end,
                awaitingPayment ? SpotBookingStatus.EN_ATTENTE_PAIEMENT : SpotBookingStatus.CONFIRMEE,
                mode,
                unitPrice,
                total,
                online,
                rate.id(),
                rate.rateBp(),
                paymentExpiresAt,
                terms == null ? null : terms.windowHours(),
                terms == null ? null : terms.beforePercent(),
                terms == null ? null : terms.afterPercent()));
        try {
            booking = bookings.saveAndFlush(booking);
        } catch (DataIntegrityViolationException ex) {
            throw overlap();
        }
        if (mode != PaymentMode.EN_LIGNE) {
            // 8.4, étape 1 : le paiement direct attendu à l'établissement ; en mode mixte, le solde.
            payments.requestCash(
                    TransactionType.PLACE,
                    booking.getId(),
                    booking.getClientId(),
                    parkingId,
                    mode == PaymentMode.MIXTE ? PaymentPurpose.SOLDE : PaymentPurpose.TOTAL,
                    total - online);
        }
        if (fresh) {
            notices.booked(booking, spot);
        }
        return booking;
    }

    /** F-CLI-41 : mes réservations de places, les plus récentes d'abord. */
    @Transactional(readOnly = true)
    public List<SpotBooking> mine(UUID clientId) {
        return bookings.findTop50ByClientIdOrderByCreatedAtDesc(clientId);
    }

    @Transactional(readOnly = true)
    public SpotBooking mine(UUID clientId, UUID bookingId) {
        return bookings.findById(bookingId)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    // ----- règles -----

    private String plate(String raw) {
        String plate = raw == null ? "" : raw.trim().toUpperCase(java.util.Locale.ROOT);
        if (plate.isEmpty() || plate.length() > 20) {
            throw new ApiException(HttpStatus.BAD_REQUEST, PLATE_REQUIRED, "Indiquez l'immatriculation du véhicule.");
        }
        return plate;
    }

    private static long unitPrice(ParkingSpot spot, SpotUnit unit) {
        Long price = switch (unit) {
            case HEURE -> spot.getPricePerHour();
            case JOUR -> spot.getPricePerDay();
            case MOIS -> spot.getPricePerMonth();
        };
        if (price == null) {
            throw new ApiException(
                    HttpStatus.CONFLICT, UNIT_NOT_AVAILABLE, "Cette place ne se réserve pas à cette durée.");
        }
        return price;
    }

    /** Fin de période à l'heure de Dakar : un mois est un mois du calendrier. */
    static Instant end(Instant start, SpotUnit unit, int quantity) {
        ZonedDateTime from = start.atZone(BusinessTime.ZONE);
        return switch (unit) {
            case HEURE -> from.plusHours(quantity).toInstant();
            case JOUR -> from.plusDays(quantity).toInstant();
            case MOIS -> from.plusMonths(quantity).toInstant();
        };
    }

    /** Le choix du mode dépend des modules et de l'établissement, comme pour une location (8.1, 9.7). */
    private PaymentMode chooseMode(PaymentMode asked, UUID clientId, UUID parkingId, boolean renewal) {
        PaymentMode mode = asked;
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
        if (direct && !renewal && !parkings.info(parkingId).acceptsCash()) {
            throw new ApiException(
                    HttpStatus.CONFLICT, CASH_NOT_ACCEPTED, "Cet établissement n'accepte pas le paiement direct.");
        }
        if (direct && !renewal && cashBlocks.isBlocked(parkingId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    CASH_BLOCKED,
                    "Le paiement direct est coupé pour cet établissement jusqu'au règlement de ses commissions.");
        }
        int required = policies.of(parkingId).directDepositPercent();
        if (mode == PaymentMode.ESPECES && required > 0 && !renewal) {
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

    private Instant pendingLimit(UUID clientId) {
        bookings.lockKey("spot-pending-payments:" + clientId);
        Instant now = clock.instant();
        if (bookings.countAwaitingPayment(clientId, now) >= settings.getInt("payment.max_pending_per_client")) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    TOO_MANY_PENDING_PAYMENTS,
                    "Vous avez trop de réservations en attente de paiement. Payez-en une ou attendez son expiration.");
        }
        return now.plus(Duration.ofMinutes(settings.getInt("payment.expiry_minutes")));
    }

    private String reference() {
        return "PLA-%d-%06d".formatted(BusinessTime.toLocal(clock.instant()).getYear(), bookings.nextNumber());
    }

    private static ApiException overlap() {
        return new ApiException(HttpStatus.CONFLICT, OVERLAP, "Cette place est déjà réservée sur cette période.");
    }
}
