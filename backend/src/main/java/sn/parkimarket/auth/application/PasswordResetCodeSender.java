package sn.parkimarket.auth.application;

import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.notification.application.OtpNotifier;

/**
 * Envoi hors de la requête : ni son délai ni son échec ne doivent distinguer un compte existant d'un
 * identifiant inconnu (F-CLI-03).
 */
@Component
@RequiredArgsConstructor
class PasswordResetCodeSender {

    private final OtpNotifier notifier;

    @Async
    @TransactionalEventListener
    void send(PasswordResetCodeIssued issued) {
        if (issued.phone() != null) {
            attempt(() -> notifier.sendBySms(issued.phone(), issued.code(), issued.validity()));
        }
        if (issued.email() != null) {
            attempt(() -> notifier.sendByEmail(issued.email(), issued.code(), issued.validity()));
        }
    }

    private static void attempt(Runnable send) {
        try {
            send.run();
        } catch (ApiException ignored) {
            // Déjà journalisé, sans le code, par OtpNotifier ; l'autre canal est tout de même essayé.
        }
    }
}
