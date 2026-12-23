package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.UserService;

/**
 * Client non présenté (8.4, RG-21, RG-22). La part remboursable de ce qui a été payé en ligne part tout de suite, selon
 * le barème « après le début » de la politique figée sur la réservation. La part gardée reste bloquée pendant le délai de
 * contestation ({@code rental.no_show_contest_hours}) ; sans contestation elle est libérée, commission au taux figé. Avec
 * contestation, l'administrateur tranche : absence confirmée (fonds libérés) ou annulée (client remboursé à 100 %, aucune
 * commission, compteur d'absences corrigé). Un paiement direct non encaissé ne donne lieu à rien (RG-22), mais l'absence
 * peut quand même être contestée, car elle compte dans la limite d'absences du client.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class NoShowService {

    public static final String TYPE = "RENTAL_NO_SHOW_CONTESTED";
    public static final String CONFIRMED = "ABSENCE_CONFIRMEE";
    public static final String CANCELLED = "ABSENCE_ANNULEE";
    public static final String CONTEST_CLOSED = "NO_SHOW_CONTEST_CLOSED";
    public static final String NOTHING_TO_DECIDE = "NO_SHOW_NOTHING_TO_DECIDE";

    private static final int BATCH = 200;

    private final ReservationRepository reservations;
    private final CancellationScales scales;
    private final PaymentService payments;
    private final FundsReleaseService funds;
    private final AdminAlertService alerts;
    private final SettingService settings;
    private final UserService users;
    private final ReservationNotices notices;
    private final Clock clock;

    /** Après {@code markNoShow} : rembourse la part remboursable, ouvre le délai de contestation, prévient le client. */
    void declared(Reservation reservation) {
        Instant now = clock.instant();
        int percent = scales.of(reservation).refundPercent(reservation.getStartAt(), now);
        long refunded = payments.cancelTransaction(
                TransactionType.LOCATION, reservation.getId(), percent, RefundReason.NO_SHOW);
        var money = payments.onlineMoney(TransactionType.LOCATION, reservation.getId());
        long kept = Math.max(0, money.paid() - money.refunded());
        Instant until = now.plus(Duration.ofHours(settings.getInt("rental.no_show_contest_hours")));
        reservation.startNoShowContest(until);
        notices.noShow(reservation, refunded, kept, until);
    }

    /** Le client conteste son absence, avant l'heure limite : les fonds restent bloqués, l'administrateur est alerté. */
    public Reservation contest(UUID clientId, UUID reservationId) {
        Reservation reservation = reservations
                .lockById(reservationId)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        try {
            reservation.contestNoShow(clock.instant());
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.CONFLICT, CONTEST_CLOSED, "Cette absence ne peut plus être contestée.");
        }
        var money = payments.onlineMoney(TransactionType.LOCATION, reservationId);
        long kept = Math.max(0, money.paid() - money.refunded());
        alerts.open(
                TYPE,
                "RESERVATION",
                reservationId,
                reservation.getParkingId(),
                "Le client conteste son absence à la location " + reservation.getReference() + " : " + kept
                        + " FCFA gardés, bloqués");
        notices.noShowContested(reservation);
        reservation.getOptions().size();
        return reservation;
    }

    /** Le délai de contestation est passé sans contestation : la part gardée est libérée (RG-21). */
    public int settleElapsed() {
        int done = 0;
        for (Reservation due : reservations.dueForNoShowSettlement(clock.instant(), PageRequest.of(0, BATCH))) {
            Reservation reservation = reservations.lockById(due.getId()).orElseThrow();
            if (reservation.getStatus() == ReservationStatus.NON_PRESENTE
                    && reservation.getNoShowSettledAt() == null
                    && reservation.getNoShowContestedAt() == null) {
                funds.release(reservation, 100);
                reservation.settleNoShow("CONFIRMEE", clock.instant());
                done++;
            }
        }
        return done;
    }

    /** Appelé par le traitement de l'alerte : le motif est obligatoire. */
    public void decide(UUID reservationId, String choice, String note) {
        Reservation reservation = reservations.lockById(reservationId).orElseThrow();
        if (reservation.getStatus() != ReservationStatus.NON_PRESENTE
                || reservation.getNoShowContestedAt() == null
                || reservation.getNoShowSettledAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, NOTHING_TO_DECIDE, "Cette absence n'a rien à trancher.");
        }
        Instant now = clock.instant();
        String label;
        if (CONFIRMED.equals(choice)) {
            funds.release(reservation, 100);
            reservation.settleNoShow("CONFIRMEE", now);
            label = "absence confirmée, les fonds gardés sont libérés à l'établissement";
        } else {
            var money = payments.onlineMoney(TransactionType.LOCATION, reservationId);
            long kept = Math.max(0, money.paid() - money.refunded());
            if (kept > 0) {
                payments.refundAmount(TransactionType.LOCATION, reservationId, kept, RefundReason.NO_SHOW_CANCELLED);
            }
            users.cancelNoShow(reservation.getClientId());
            reservation.settleNoShow("ANNULEE", now);
            label = "absence annulée, le client est remboursé à 100 %";
        }
        notices.noShowDecided(reservation, label + (note == null || note.isBlank() ? "" : " (" + note.strip() + ")"));
    }
}
