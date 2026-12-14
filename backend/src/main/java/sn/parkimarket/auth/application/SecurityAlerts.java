package sn.parkimarket.auth.application;

import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import sn.parkimarket.notification.application.SecurityAlertNotifier.Change;
import sn.parkimarket.user.domain.User;

/**
 * Alerte le titulaire quand son e-mail ou son mot de passe change : à l'adresse prouvée, sinon par
 * SMS. Le message part une fois l'opération validée, hors de la requête.
 */
@Service
@RequiredArgsConstructor
public class SecurityAlerts {

    private final ContactChannels contacts;
    private final ApplicationEventPublisher events;

    public void passwordChanged(User user) {
        String email = contacts.verifiedEmail(user).orElse(null);
        alert(Change.PASSWORD, email, user);
    }

    /** @param previousVerifiedEmail ancienne adresse si elle était prouvée, sinon {@code null} */
    public void emailChanged(User user, String previousVerifiedEmail) {
        alert(Change.EMAIL, previousVerifiedEmail, user);
    }

    /** F-ADM-10 : le motif reste dans le journal, il n'est pas envoyé. */
    public void accountSuspended(User user) {
        alert(Change.SUSPENDED, contacts.verifiedEmail(user).orElse(null), user);
    }

    public void accountReactivated(User user) {
        alert(Change.REACTIVATED, contacts.verifiedEmail(user).orElse(null), user);
    }

    private void alert(Change change, String email, User user) {
        String phone = email == null ? contacts.smsNumber(user).orElse(null) : null;
        if (email != null || phone != null) {
            events.publishEvent(new SecurityAlertRaised(change, email, phone));
        }
    }
}
