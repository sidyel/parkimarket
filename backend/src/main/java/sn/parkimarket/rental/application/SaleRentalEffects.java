package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/**
 * Ce qu'une vente change sur les locations du véhicule (RG-32, F-PRO-22). Les locations futures sont annulées avec
 * remboursement de ce qui a été payé en ligne ; un montant payé en direct est indiqué à l'établissement, qui le rend,
 * et une alerte « À traiter » s'ouvre.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SaleRentalEffects {

    private static final EnumSet<ReservationStatus> AFFECTED =
            EnumSet.of(ReservationStatus.CONFIRMEE, ReservationStatus.EN_ATTENTE_CONFIRMATION);

    private final ReservationRepository reservations;
    private final PaymentService payments;
    private final ReservationNotices notices;
    private final AdminAlertService alerts;
    private final Clock clock;

    /** @param cashToReturn montant payé en direct que l'établissement doit rendre */
    public record Affected(UUID id, String reference, UUID clientId, Instant start, long cashToReturn) {}

    /** F-PRO-22 : une location en cours empêche la remise de la vente. */
    @Transactional(readOnly = true)
    public boolean inProgress(UUID vehicleId) {
        return reservations.existsByVehicleIdAndStatus(vehicleId, ReservationStatus.EN_COURS);
    }

    /** RG-32 : l'avertissement avant de conclure, la liste de ce qui sera annulé. */
    @Transactional(readOnly = true)
    public List<Affected> upcoming(UUID vehicleId) {
        return affected(vehicleId).stream().map(this::describe).toList();
    }

    /** RG-32 : annule les locations futures du véhicule vendu. */
    public List<Affected> cancelUpcoming(UUID vehicleId) {
        List<Affected> done = affected(vehicleId).stream()
                .map(reservation -> {
                    Affected description = describe(reservation);
                    if (reservation.getStatus() == ReservationStatus.CONFIRMEE) {
                        reservation.cancelByParking("Véhicule vendu", clock.instant());
                        long refunded = payments.cancelTransaction(
                                TransactionType.LOCATION, reservation.getId(), 100, RefundReason.CANCELLED_BY_PARKING);
                        notices.cancelledByParking(reservation, refunded);
                    } else {
                        reservation.refuse();
                        payments.closeTransaction(TransactionType.LOCATION, reservation.getId(), RefundReason.REFUSED);
                        notices.refused(reservation);
                    }
                    if (description.cashToReturn() > 0) {
                        alerts.open(
                                "SALE_CASH_TO_RETURN",
                                "RESERVATION",
                                reservation.getId(),
                                reservation.getParkingId(),
                                "Vente conclue : " + description.cashToReturn() + " FCFA payés en direct pour la"
                                        + " location " + reservation.getReference() + " sont à rendre au client");
                    }
                    return description;
                })
                .toList();
        reservations.flush();
        return done;
    }

    private List<Reservation> affected(UUID vehicleId) {
        return reservations.findByVehicleIdAndStatusInAndEndAtGreaterThanOrderByStartAt(
                vehicleId, AFFECTED, clock.instant());
    }

    private Affected describe(Reservation reservation) {
        var money = payments.onlineMoney(TransactionType.LOCATION, reservation.getId());
        return new Affected(
                reservation.getId(),
                reservation.getReference(),
                reservation.getClientId(),
                reservation.getStartAt(),
                money.cashReceived());
    }
}
