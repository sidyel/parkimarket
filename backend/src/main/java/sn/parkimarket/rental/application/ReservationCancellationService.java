package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.listing.application.RentalPolicyService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.CancellationScale;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/**
 * Annulation d'une réservation (9.3). Par le client : une réservation encore en attente (de paiement ou de réponse)
 * s'annule sans frais, une réservation confirmée suit le barème de la politique de l'établissement, appliqué aux
 * sommes payées en ligne seulement (RG-22 : rien n'est dû pour une somme non encaissée). Par l'établissement :
 * toujours 100 % (RG-20).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ReservationCancellationService {

    public static final String NOT_CANCELLABLE = "RESERVATION_NOT_CANCELLABLE";
    public static final String CANCEL_AFTER_COLLECTION = "CANCEL_AFTER_COLLECTION";

    /** @param refundPercent part des sommes payées en ligne qui sera remboursée */
    public record Quote(int refundPercent, long refundAmount) {}

    private final ReservationRepository reservations;
    private final RentalPolicyService policies;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final AdminAlertService alerts;
    private final SettingService settings;
    private final ReservationNotices notices;
    private final Clock clock;

    /** Ce que le client récupérerait s'il annulait maintenant (sans rien changer). */
    @Transactional(readOnly = true)
    public Quote quote(UUID clientId, UUID reservationId) {
        Reservation reservation = clientReservation(clientId, reservationId, false);
        int percent = clientPercent(reservation);
        return new Quote(percent, payments.refundable(TransactionType.LOCATION, reservation.getId(), percent));
    }

    public Reservation cancelByClient(UUID clientId, UUID reservationId, String reason) {
        Reservation reservation = clientReservation(clientId, reservationId, true);
        int percent = clientPercent(reservation);
        if (payments.hasCollectedCash(TransactionType.LOCATION, reservation.getId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    CANCEL_AFTER_COLLECTION,
                    "Un paiement a déjà été encaissé : contactez l'établissement.");
        }
        reservation.cancelByClient(reason, clock.instant());
        long refunded = payments.cancelTransaction(
                TransactionType.LOCATION, reservation.getId(), percent, RefundReason.CANCELLED_BY_CLIENT);
        notices.cancelledByClient(reservation, refunded);
        return ready(reservation);
    }

    /** RG-20 : l'établissement annule une réservation confirmée, le client est remboursé à 100 %. */
    public Reservation cancelByParking(UUID ownerId, UUID reservationId, String reason) {
        Reservation reservation = reservations
                .lockById(reservationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        parkings.require(ownerId, reservation.getParkingId(), true);
        try {
            reservation.cancelByParking(reason, clock.instant());
        } catch (IllegalStateException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_CANCELLABLE, "Cette réservation ne peut plus être annulée.");
        }
        long refunded = payments.cancelTransaction(
                TransactionType.LOCATION, reservation.getId(), 100, RefundReason.CANCELLED_BY_PARKING);
        notices.cancelledByParking(reservation, refunded);
        reservations.flush();
        long recent = reservations.countCancelledByParking(
                reservation.getParkingId(),
                clock.instant().minus(Duration.ofDays(settings.getInt("rental.parking_cancellation_alert_days"))));
        if (recent > settings.getInt("rental.parking_cancellation_alert_count")) {
            alerts.open(
                    "PARKING_CANCELLATIONS",
                    "PARKING",
                    reservation.getParkingId(),
                    reservation.getParkingId(),
                    recent + " annulations par l'établissement sur la période : à examiner (RG-20)");
        }
        return ready(reservation);
    }

    private int clientPercent(Reservation reservation) {
        return switch (reservation.getStatus()) {
            case EN_ATTENTE_PAIEMENT, EN_ATTENTE_CONFIRMATION -> 100; // encore en attente : sans frais
            case CONFIRMEE -> scale(reservation).refundPercent(reservation.getStartAt(), clock.instant());
            default ->
                throw new ApiException(
                        HttpStatus.CONFLICT, NOT_CANCELLABLE, "Cette réservation ne peut plus être annulée.");
        };
    }

    private CancellationScale scale(Reservation reservation) {
        String policy = policies.of(reservation.getParkingId())
                .cancellationPolicy()
                .name()
                .toLowerCase(java.util.Locale.ROOT);
        return new CancellationScale(
                settings.getInt("cancellation." + policy + ".window_hours"),
                settings.getInt("cancellation." + policy + ".before_percent"),
                settings.getInt("cancellation." + policy + ".after_percent"));
    }

    private Reservation clientReservation(UUID clientId, UUID id, boolean lock) {
        var found = lock ? reservations.lockById(id) : reservations.findById(id);
        Reservation reservation = found.filter(
                        candidate -> candidate.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (reservation.getStatus() == ReservationStatus.EN_COURS) {
            throw new ApiException(HttpStatus.CONFLICT, NOT_CANCELLABLE, "La location est en cours.");
        }
        return reservation;
    }

    private static Reservation ready(Reservation reservation) {
        reservation.getOptions().size();
        return reservation;
    }
}
