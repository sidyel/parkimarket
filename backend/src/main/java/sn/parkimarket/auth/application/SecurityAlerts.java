package sn.parkimarket.auth.application;

import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.notification.application.SecurityAlertNotifier.Change;
import sn.parkimarket.user.domain.User;

/**
 * Alerte le titulaire quand son e-mail ou son mot de passe change : à l'adresse prouvée, sinon par
 * SMS. Le message part une fois l'opération validée, hors de la requête.
 */
@Service
@RequiredArgsConstructor
public class SecurityAlerts {

    static final String SUPPORT_EMAIL = "support.email";
    static final String SUPPORT_PHONE = "support.phone";

    private final ContactChannels contacts;
    private final ApplicationEventPublisher events;
    private final SettingService settings;

    public void passwordChanged(User user) {
        String email = contacts.verifiedEmail(user).orElse(null);
        alert(Change.PASSWORD, email, user, null);
    }

    /** @param previousVerifiedEmail ancienne adresse si elle était prouvée, sinon {@code null} */
    public void emailChanged(User user, String previousVerifiedEmail) {
        alert(Change.EMAIL, previousVerifiedEmail, user, null);
    }

    /** F-ADM-10 : le motif reste dans le journal, il n'est pas envoyé. */
    public void accountSuspended(User user) {
        alert(Change.SUSPENDED, contacts.verifiedEmail(user).orElse(null), user, support());
    }

    public void accountReactivated(User user) {
        alert(Change.REACTIVATED, contacts.verifiedEmail(user).orElse(null), user, null);
    }

    /** Adresse et numéro renseignés par l'administrateur, ou {@code null} s'il n'y en a aucun. */
    private String support() {
        String contact = Stream.of(SUPPORT_EMAIL, SUPPORT_PHONE)
                .map(settings::getText)
                .flatMap(Optional::stream)
                .collect(Collectors.joining(", "));
        return contact.isEmpty() ? null : contact;
    }

    private void alert(Change change, String email, User user, String support) {
        String phone = email == null ? contacts.smsNumber(user).orElse(null) : null;
        if (email != null || phone != null) {
            events.publishEvent(new SecurityAlertRaised(change, email, phone, support));
        }
    }
}
