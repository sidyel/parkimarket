package sn.parkimarket.sale.application;

import java.text.NumberFormat;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** 13.2 : messages au client et à l'établissement au fil des essais, offres et achats (application et SMS). */
@Component
@RequiredArgsConstructor
public class SaleNotices {

    public static final String STAFF_OFFERS = "/espace/ventes";
    public static final String CLIENT_PURCHASES = "/mes-achats";

    private final NotificationService notifications;
    private final UserService users;
    private final ParkingAccess parkings;
    private final ContactChannels contacts;
    private final MessageSource messages;

    public void toClient(UUID clientId, String type, String key, String link, Object... arguments) {
        send(clientId, type, key, link, arguments);
    }

    public void toStaff(UUID parkingId, String type, String key, Object... arguments) {
        parkings.staffOf(parkingId).forEach(person -> send(person, type, key, STAFF_OFFERS, arguments));
    }

    public String name(UUID userId) {
        return users.displayNames(java.util.List.of(userId)).get(userId);
    }

    public java.util.Map<UUID, String> names(java.util.Collection<UUID> ids) {
        return users.displayNames(ids);
    }

    public static String date(java.time.Instant at) {
        return java.time.format.DateTimeFormatter.ofPattern("d/MM/yyyy à HH:mm", Locale.FRANCE)
                .format(at.atZone(java.time.ZoneId.of("Africa/Dakar")));
    }

    public static String amount(long value) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value).replace('\u202f', '\u00a0') + " FCFA";
    }

    private void send(UUID userId, String type, String key, String link, Object... arguments) {
        User user = users.findById(userId).orElseThrow();
        notifications.send(new Notice(
                user.getId(),
                type,
                text(key + ".title"),
                text(key + ".detail", arguments),
                link,
                contacts.verifiedEmail(user).orElse(null),
                contacts.smsNumber(user).orElse(null),
                text(key + ".body")));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
