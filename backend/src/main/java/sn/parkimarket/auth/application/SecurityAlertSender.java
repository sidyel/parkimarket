package sn.parkimarket.auth.application;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import sn.parkimarket.notification.application.SecurityAlertNotifier;

/** Envoie les alertes après validation de la transaction qui les a causées. */
@Component
@RequiredArgsConstructor
class SecurityAlertSender {

    private final SecurityAlertNotifier notifier;

    @Async
    @TransactionalEventListener
    void send(SecurityAlertRaised alert) {
        if (alert.email() != null) {
            notifier.sendByEmail(alert.email(), alert.change(), alert.support());
        } else {
            notifier.sendBySms(alert.phone(), alert.change(), alert.support());
        }
    }
}
