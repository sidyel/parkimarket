package sn.parkimarket.rental.application;

import java.time.Clock;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/** 8.6, 9.6 : une réservation non payée à temps expire, le calendrier est libéré et le paiement en attente annulé. */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional
public class ReservationExpiryService {

    private static final int BATCH = 200;

    private final ReservationRepository reservations;
    private final PaymentService payments;
    private final ReservationNotices notices;
    private final Clock clock;

    /** @return nombre de réservations expirées */
    public int expireDue() {
        List<Reservation> due = reservations.dueForPaymentExpiry(clock.instant(), PageRequest.of(0, BATCH));
        due.forEach(this::expire);
        if (!due.isEmpty()) {
            log.info("{} réservation(s) non payée(s) expirée(s)", due.size());
        }
        return due.size();
    }

    /** Expire tout de suite, sans attendre l'heure limite (simulation en développement). */
    public void expireNow(UUID reservationId) {
        Reservation reservation = reservations.lockById(reservationId).orElseThrow();
        if (reservation.getStatus() == ReservationStatus.EN_ATTENTE_PAIEMENT) {
            expire(reservation);
        }
    }

    /** RG-18 : sans réponse de l'établissement dans le délai, la réservation expire et l'acompte est remboursé. */
    public int expireUnanswered() {
        int expired = 0;
        for (Reservation due : reservations.dueForConfirmation(clock.instant(), PageRequest.of(0, BATCH))) {
            Reservation reservation = reservations.lockById(due.getId()).orElseThrow();
            if (reservation.getStatus() != ReservationStatus.EN_ATTENTE_CONFIRMATION) {
                continue;
            }
            reservation.expireUnanswered();
            payments.closeTransaction(
                    TransactionType.LOCATION,
                    reservation.getId(),
                    sn.parkimarket.payment.domain.RefundReason.NOT_ANSWERED);
            notices.unanswered(reservation);
            expired++;
        }
        return expired;
    }

    private void expire(Reservation reservation) {
        reservation.expire();
        payments.cancelPending(TransactionType.LOCATION, reservation.getId());
    }
}
