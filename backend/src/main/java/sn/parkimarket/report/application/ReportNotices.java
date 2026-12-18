package sn.parkimarket.report.application;

import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.user.application.UserService;

/** F-ADM-22 : l'avertissement envoyé à la personne visée par un signalement, avec le texte de l'administrateur. */
@Component
@RequiredArgsConstructor
class ReportNotices {

    private final NotificationService notifications;
    private final UserService users;
    private final ContactChannels contacts;
    private final MessageSource messages;

    void warn(UUID userId, String text) {
        var user = users.findById(userId).orElseThrow();
        notifications.send(new Notice(
                user.getId(),
                "REPORT_WARNING",
                message("report.warning.title"),
                message("report.warning.detail", text),
                null,
                contacts.verifiedEmail(user).orElse(null),
                contacts.smsNumber(user).orElse(null),
                message("report.warning.body")));
    }

    private String message(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
