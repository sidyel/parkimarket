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
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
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
    public static final String CANCEL_AFTER_END = "CANCEL_AFTER_END";

    /** @param refundPercent part des sommes payées en ligne qui sera remboursée */
    public record Quote(int refundPercent, long refundAmount) {}

    private final ReservationRepository reservations;
    private final CancellationScales scales;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final sn.parkimarket.finance.application.CommissionService commissions;
    private final AdminAlertService alerts;
    private final SettingService settings;
    private final ReservationNotices notices;
    private final FundsReleaseService funds;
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
        if (percent < 100) {
            // RG-21 : la part gardée est libérée tout de suite, commission au taux figé sur ce qui est gardé ;
            // en mode mixte seul l'acompte gardé compte, rien n'est dû sur le solde non encaissé (RG-22).
            funds.release(reservation, 100);
        }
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
        returnCash(reservation);
        alerts.resolve(UnfinishedRentalService.TYPE, reservation.getId()); // 9.6 : l'alerte n'a plus d'objet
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

    /**
     * RG-21 : un paiement direct déjà encaissé est rendu au client par l'établissement. La commission suit ce que
     * l'établissement garde : annulée si elle est à régler, crédit au règlement suivant si elle est déjà réglée. Un
     * administrateur en est averti, car la plateforme ne voit pas les espèces rendues.
     */
    private void returnCash(Reservation reservation) {
        var returned = payments.returnCollectedCash(TransactionType.LOCATION, reservation.getId(), clock.instant());
        returned.forEach(cash -> commissions.cancelOrCredit(cash.paymentId()));
        long total = returned.stream()
                .mapToLong(sn.parkimarket.payment.application.PaymentService.ReturnedCash::amount)
                .sum();
        if (total > 0) {
            notices.cashToReturn(reservation, total);
            alerts.open(
                    "CASH_CANCELLED",
                    "RESERVATION",
                    reservation.getId(),
                    reservation.getParkingId(),
                    "Réservation " + reservation.getReference() + " annulée après encaissement : " + total
                            + " FCFA à rendre au client en espèces");
        }
    }

    /**
     * 9.6, décision de l'administrateur : la location restée confirmée après sa fin n'a pas eu lieu. Le client est
     * remboursé à 100 %, aucune commission ; le paiement direct en attente est annulé (RG-22), un encaissement déjà fait
     * est rendu comme à l'annulation par l'établissement. Elle ne compte pas dans l'alerte d'annulations répétées.
     */
    void cancelNotHeld(Reservation reservation, String reason) {
        reservation.cancelByParking(reason, clock.instant());
        long refunded = payments.cancelTransaction(
                TransactionType.LOCATION, reservation.getId(), 100, RefundReason.CANCELLED_BY_PARKING);
        notices.cancelledByParking(reservation, refunded);
        returnCash(reservation);
    }

    private int clientPercent(Reservation reservation) {
        return switch (reservation.getStatus()) {
            case EN_ATTENTE_PAIEMENT, EN_ATTENTE_CONFIRMATION -> 100; // encore en attente : sans frais
            case CONFIRMEE -> {
                if (clock.instant().isAfter(reservation.getEndAt())) {
                    // 9.6 : la fin prévue est passée, l'établissement et l'administrateur règlent la suite.
                    throw new ApiException(
                            HttpStatus.CONFLICT,
                            CANCEL_AFTER_END,
                            "La location est terminée : contactez l'établissement.");
                }
                yield scales.of(reservation).refundPercent(reservation.getStartAt(), clock.instant());
            }
            default ->
                throw new ApiException(
                        HttpStatus.CONFLICT, NOT_CANCELLABLE, "Cette réservation ne peut plus être annulée.");
        };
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
