package sn.parkimarket.parking.application;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** 13.2 : « validé, refusé, suspendu » au propriétaire ; le motif n'est pas envoyé par SMS. */
@Component
@RequiredArgsConstructor
class EstablishmentNotices {

    enum Decision {
        VALIDATED,
        REJECTED,
        SUSPENDED,
        REACTIVATED
    }

    private final NotificationService notifications;
    private final UserService users;
    private final ContactChannels contacts;
    private final MessageSource messages;

    void tell(Parking parking, Decision decision) {
        User owner = users.findById(parking.getOwnerId()).orElseThrow();
        String key = "establishment." + decision.name().toLowerCase(Locale.ROOT);
        String title = text(key + ".title");
        String sms = text(key + ".body", parking.getName());
        String body = parking.getStatusReason() == null
                ? sms
                : sms + " " + text("establishment.reason", parking.getStatusReason());
        notifications.send(new Notice(
                owner.getId(),
                "ESTABLISHMENT_" + decision.name(),
                title,
                body,
                "/mes-etablissements/" + parking.getId(),
                contacts.verifiedEmail(owner).orElse(null),
                contacts.smsNumber(owner).orElse(null),
                sms));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
