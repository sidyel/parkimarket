package sn.parkimarket.parking.application;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;
import sn.parkimarket.admin.application.SeoService;
import sn.parkimarket.notification.application.SmsSender;

/** F-PRO-04 : le SMS avec le lien d'inscription. Un échec d'envoi n'annule pas l'invitation. */
@Slf4j
@Component
@RequiredArgsConstructor
class ManagerInvitationSms {

    private final SmsSender sms;
    private final SeoService seo;
    private final MessageSource messages;

    @TransactionalEventListener
    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    public void on(ManagerInvited event) {
        String text = messages.getMessage(
                "manager.invited.signup",
                new Object[] {event.establishments(), seo.config().siteUrl() + "/inscription"},
                Locale.FRENCH);
        try {
            sms.send(event.phone(), text);
        } catch (RuntimeException ex) {
            log.error(
                    "Échec d'envoi d'une invitation de gestionnaire ({})",
                    ex.getClass().getSimpleName());
        }
    }
}
