package sn.parkimarket.listing.application;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** 13.2 : décisions de modération ; le motif n'est pas envoyé par SMS. */
@Component
@RequiredArgsConstructor
class ListingNotices {

    enum Decision {
        APPROVED,
        REJECTED,
        CORRECTION,
        SUSPENDED,
        REACTIVATED,
        CHANGE_APPROVED,
        CHANGE_REJECTED
    }

    private final NotificationService notifications;
    private final ParkingAccess parkings;
    private final UserService users;
    private final ContactChannels contacts;
    private final MessageSource messages;

    void tell(Listing listing, Decision decision, String reason) {
        User owner = users.findById(parkings.ownerOf(listing.getParkingId())).orElseThrow();
        String key = "listing." + decision.name().toLowerCase(Locale.ROOT);
        String sms = text(key + ".body", listing.getTitle());
        notifications.send(new Notice(
                owner.getId(),
                "LISTING_" + decision.name(),
                text(key + ".title"),
                reason == null ? sms : sms + " " + text("establishment.reason", reason),
                "/espace/annonces/" + listing.getId(),
                contacts.verifiedEmail(owner).orElse(null),
                contacts.smsNumber(owner).orElse(null),
                sms));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
