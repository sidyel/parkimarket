package sn.parkimarket.admin.application;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import sn.parkimarket.notification.application.EmailSender;
import sn.parkimarket.user.application.UserService;

/**
 * Prévient les administrateurs par e-mail à chaque nouvelle alerte, une fois la transaction validée. Le message ne
 * contient ni nom, ni numéro, ni montant : seulement le type et le lien. Un échec d'envoi n'annule rien.
 */
@Slf4j
@Component
@RequiredArgsConstructor
class AdminAlertMailer {

    private final UserService users;
    private final EmailSender email;
    private final SeoService seo;
    private final MessageSource messages;

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void on(AdminAlertOpened event) {
        String label = messages.getMessage("admin.alert.type." + event.type(), null, event.type(), Locale.FRENCH);
        String subject = messages.getMessage("admin.alert.subject", new Object[] {label}, Locale.FRENCH);
        String body = messages.getMessage(
                "admin.alert.body", new Object[] {label, seo.config().siteUrl() + "/admin/a-traiter"}, Locale.FRENCH);
        for (String address : users.administratorEmails()) {
            try {
                email.send(address, subject, body);
            } catch (RuntimeException ex) {
                log.error(
                        "Échec d'envoi d'une alerte administrateur ({})",
                        ex.getClass().getSimpleName());
            }
        }
    }
}
