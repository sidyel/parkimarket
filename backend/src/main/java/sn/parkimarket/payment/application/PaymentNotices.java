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
    }

    private void send(Payment payment, long value, String type, String key, String description) {
        User payer = users.findById(payment.getPayerId()).orElseThrow();
        String amount = NumberFormat.getIntegerInstance(Locale.FRANCE).format(value) + " FCFA";
        notifications.send(new Notice(
                payer.getId(),
                type,
                text(key + ".title"),
                text(key + ".detail", amount, description),
                "/espace/reservations",
                contacts.verifiedEmail(payer).orElse(null),
                contacts.smsNumber(payer).orElse(null),
                text(key + ".body")));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
