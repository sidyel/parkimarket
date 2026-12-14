package sn.parkimarket.notification.application;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

/**
 * Prévient le titulaire d'un compte que son accès ou une information de connexion vient de changer. Un échec
 * d'envoi n'annule jamais l'opération qu'il signale.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SecurityAlertNotifier {

    /** Ce qui vient de changer. */
    public enum Change {
        EMAIL("alert.email.changed"),
        PASSWORD("alert.password.changed"),
        SUSPENDED("alert.account.suspended"),
        REACTIVATED("alert.account.reactivated");

        private final String messageKey;

        Change(String messageKey) {
            this.messageKey = messageKey;
        }
    }

    private final SmsSender sms;
    private final EmailSender email;
    private final MessageSource messages;

    /** @param support coordonnées de l'assistance à ajouter, ou {@code null} */
    public void sendByEmail(String address, Change change, String support) {
        attempt(() -> email.send(address, text("alert.subject"), body(change, support)));
    }

    public void sendBySms(String phone, Change change, String support) {
        attempt(() -> sms.send(phone, body(change, support)));
    }

    private String body(Change change, String support) {
        String body = text(change.messageKey);
        return support == null
                ? body
                : body + " " + messages.getMessage("alert.support", new Object[] {support}, Locale.FRENCH);
    }

    private String text(String key) {
        return messages.getMessage(key, null, Locale.FRENCH);
    }

    private static void attempt(Runnable send) {
        try {
            send.run();
        } catch (RuntimeException ex) {
            log.error(
                    "Échec d'envoi d'une alerte de sécurité ({})", ex.getClass().getSimpleName());
        }
    }
}
