package sn.parkimarket.user.application;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.user.domain.IdentityDocument;
import sn.parkimarket.user.domain.User;

/** Une pièce refusée est signalée au client ; le SMS ne dit rien de la pièce ni du motif (13.2). */
@Component
@RequiredArgsConstructor
class IdentityNotices {

    private final NotificationService notifications;
    private final ContactChannels contacts;
    private final MessageSource messages;

    void documentRejected(User user, IdentityDocument document) {
        String type = text("identity.document." + document.getType().name().toLowerCase(Locale.ROOT));
        String body = text("identity.document.rejected.detail", type) + " "
                + text("establishment.reason", document.getRejectionReason());
        notifications.send(new Notice(
                user.getId(),
                "IDENTITY_DOCUMENT_REJECTED",
                text("identity.document.rejected.title"),
                body,
                "/espace/profil",
                contacts.verifiedEmail(user).orElse(null),
                contacts.smsNumber(user).orElse(null),
                text("identity.document.rejected.body")));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
