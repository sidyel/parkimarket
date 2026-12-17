package sn.parkimarket.rental.application;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/** Suivi des paiements directs d'une location : silence du client (8.4) et encaissement oublié (8.5). */
@Service
@RequiredArgsConstructor
@Transactional
public class CashFollowUpService {

    public static final String NOT_COLLECTED = "RENTAL_NOT_COLLECTED";

    private static final int BATCH = 200;

    private final ReservationRepository reservations;
    private final PaymentService payments;
    private final AdminAlertService alerts;
    private final Clock clock;

    /** @return nombre d'encaissements considérés comme confirmés */
    public int confirmSilentClients() {
        int confirmed = 0;
        for (Reservation due : reservations.dueForClientConfirmation(clock.instant(), PageRequest.of(0, BATCH))) {
            confirmed += payments.autoConfirmCash(TransactionType.LOCATION, due.getId());
            due.clientConfirmationClosed();
        }
        return confirmed;
    }

    /** @return nombre d'alertes ouvertes */
    public int alertUncollected() {
        int opened = 0;
        for (Reservation due : reservations.dueForCollectionCheck(clock.instant(), PageRequest.of(0, BATCH))) {
            if (payments.cashAwaited(TransactionType.LOCATION, due.getId())) {
                alerts.open(
                        NOT_COLLECTED,
                        "RESERVATION",
                        due.getId(),
                        due.getParkingId(),
                        "Location " + due.getReference() + " terminée sans encaissement confirmé");
                opened++;
            }
            due.uncollectedChecked();
        }
        return opened;
    }
}
