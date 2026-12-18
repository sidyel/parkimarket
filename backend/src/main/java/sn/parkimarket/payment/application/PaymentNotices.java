package sn.parkimarket.payment.application;

import java.text.NumberFormat;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.payment.domain.Payment;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** Le client est prévenu quand un paiement tardif est rétabli ou remboursé. */
@Component
@RequiredArgsConstructor
class PaymentNotices {

    private final NotificationService notifications;
    private final UserService users;
    private final ContactChannels contacts;
    private final MessageSource messages;
    private final sn.parkimarket.parking.application.ParkingAccess parkings;

    void reinstated(Payment payment, String description) {
        send(payment, payment.getAmount(), "PAYMENT_LATE_REINSTATED", "payment.reinstated", description);
    }

    void refunded(Payment payment, long amount, sn.parkimarket.payment.domain.RefundReason reason, boolean done) {
        send(
                payment,
                amount,
                done ? "PAYMENT_AUTO_REFUNDED" : "PAYMENT_REFUND_PENDING",
                done ? reason.noticeKey() : "payment.refund_pending",
                "");
        if (done) {
            // 13.2 : l'établissement est prévenu du remboursement, application et e-mail.
            parkings.staffOf(payment.getParkingId()).stream()
                    .map(id -> users.findById(id).orElseThrow())
                    .forEach(person -> notifications.send(new Notice(
                            person.getId(),
                            "PAYMENT_REFUNDED",
                            text("payment.refunded_staff.title"),
                            text("payment.refunded_staff.detail", amount(amount)),
                            "/espace/reservations",
                            contacts.verifiedEmail(person).orElse(null),
                            null,
                            text("payment.refunded_staff.body"))));
        }
    }

    private static String amount(long value) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value) + " FCFA";
    }

    private void send(Payment payment, long value, String type, String key, String description) {
        User payer = users.findById(payment.getPayerId()).orElseThrow();
        notifications.send(new Notice(
                payer.getId(),
                type,
                text(key + ".title"),
                text(key + ".detail", amount(value), description),
                // Le destinataire est le client : le lien mène à sa réservation.
                payment.getTransactionType() == sn.parkimarket.payment.domain.TransactionType.LOCATION
                        ? "/mes-reservations/" + payment.getTransactionId()
                        : (payment.getTransactionType() == sn.parkimarket.payment.domain.TransactionType.VENTE
                                ? "/mes-achats"
                                : "/mes-notifications"),
                contacts.verifiedEmail(payer).orElse(null),
                contacts.smsNumber(payer).orElse(null),
                text(key + ".body")));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
