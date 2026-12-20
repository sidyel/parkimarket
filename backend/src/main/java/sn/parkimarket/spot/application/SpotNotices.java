package sn.parkimarket.spot.application;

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
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.user.application.UserService;

/** Messages au client et à l'établissement au fil d'une réservation de place (13.2). */
@Component
@RequiredArgsConstructor
class SpotNotices {

    private static final String STAFF_LINK = "/espace/places";

    private final NotificationService notifications;
    private final UserService users;
    private final ParkingAccess parkings;
    private final ContactChannels contacts;
    private final MessageSource messages;

    void booked(SpotBooking booking, ParkingSpot spot) {
        send(
                booking.getClientId(),
                "SPOT_BOOKED",
                "spot.booked",
                "/mes-places",
                true,
                spot.getNumber(),
                booking.getReference());
        parkings.staffOf(booking.getParkingId())
                .forEach(person -> send(
                        person,
                        "SPOT_BOOKED",
                        "spot.booked_staff",
                        STAFF_LINK,
                        false,
                        spot.getNumber(),
                        booking.getReference(),
                        booking.getPlateNumber()));
    }

    void cancelled(SpotBooking booking) {
        send(booking.getClientId(), "SPOT_CANCELLED", "spot.cancelled", "/mes-places", true, booking.getReference());
        parkings.staffOf(booking.getParkingId())
                .forEach(person ->
                        send(person, "SPOT_CANCELLED", "spot.cancelled", STAFF_LINK, false, booking.getReference()));
    }

    void cashToReturn(SpotBooking booking, long amount) {
        send(
                booking.getClientId(),
                "SPOT_CASH_TO_RETURN",
                "spot.cash_to_return",
                "/mes-places",
                true,
                booking.getReference(),
                amount(amount));
    }

    /** F-CLI-42 : rappel 3 jours avant l'échéance, application, SMS et e-mail. */
    void renewal(SpotBooking next, ParkingSpot spot, String endsOn) {
        send(
                next.getClientId(),
                "SPOT_RENEWAL",
                "spot.renewal",
                "/mes-places",
                true,
                spot.getNumber(),
                endsOn,
                next.getReference());
    }

    void subscriptionEnded(UUID clientId, ParkingSpot spot) {
        send(clientId, "SPOT_SUBSCRIPTION_ENDED", "spot.subscription_ended", "/mes-places", true, spot.getNumber());
    }

    void overstay(SpotBooking booking, ParkingSpot spot, int hours, long amount) {
        send(
                booking.getClientId(),
                "SPOT_OVERSTAY",
                "spot.overstay",
                "/mes-places",
                true,
                spot.getNumber(),
                hours,
                amount(amount));
    }

    private void send(UUID userId, String type, String key, String link, boolean sms, Object... arguments) {
        var user = users.findById(userId).orElseThrow();
        notifications.send(new Notice(
                user.getId(),
                type,
                text(key + ".title"),
                text(key + ".detail", arguments),
                link,
                contacts.verifiedEmail(user).orElse(null),
                sms ? contacts.smsNumber(user).orElse(null) : null,
                text(key + ".body", arguments)));
    }

    private static String amount(long value) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value) + " FCFA";
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
