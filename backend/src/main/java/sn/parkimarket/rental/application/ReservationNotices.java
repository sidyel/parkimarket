package sn.parkimarket.rental.application;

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
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** Messages aux clients et aux établissements au fil d'une réservation (13.2). */
@Component
@RequiredArgsConstructor
class ReservationNotices {

    private final NotificationService notifications;
    private final UserService users;
    private final ParkingAccess parkings;
    private final ContactChannels contacts;
    private final MessageSource messages;

    void accepted(Reservation reservation) {
        toClient(reservation, "RESERVATION_ACCEPTED", "reservation.accepted", reservation.getReference());
    }

    void refused(Reservation reservation) {
        toClient(reservation, "RESERVATION_REFUSED", "reservation.refused", reservation.getReference());
    }

    void unanswered(Reservation reservation) {
        toClient(reservation, "RESERVATION_UNANSWERED", "reservation.unanswered", reservation.getReference());
    }

    /** 9.3 : le client annule, l'établissement est prévenu. */
    void cancelledByClient(Reservation reservation, long refunded) {
        toClient(
                reservation,
                "RESERVATION_CANCELLED",
                "reservation.cancelled_client",
                reservation.getReference(),
                amount(refunded));
        parkings.staffOf(reservation.getParkingId())
                .forEach(person -> send(
                        person,
                        "RESERVATION_CANCELLED",
                        "reservation.cancelled_by_client",
                        "/espace/reservations",
                        reservation.getReference()));
    }

    /** RG-20 : l'établissement annule, le client est remboursé à 100 %. */
    void cancelledByParking(Reservation reservation, long refunded) {
        toClient(
                reservation,
                "RESERVATION_CANCELLED",
                "reservation.cancelled_parking",
                reservation.getReference(),
                amount(refunded));
    }

    /** Étape 5 de 8.4 : « Avez-vous bien payé X FCFA ? » */
    void cashReceived(Reservation reservation, long amount) {
        toClient(
                reservation,
                "CASH_CONFIRMATION_REQUESTED",
                "reservation.cash_received",
                amount(amount),
                reservation.getReference());
    }

    /** Étape 4 de 8.4 : l'établissement est prévenu de sa dette. */
    void commissionDue(Reservation reservation, long commission) {
        send(
                parkings.ownerOf(reservation.getParkingId()),
                "COMMISSION_DUE",
                "reservation.commission_due",
                "/espace/finances",
                amount(commission),
                reservation.getReference());
    }

    /** 13.2 : rappel la veille du début. */
    void startReminder(Reservation reservation) {
        toClient(reservation, "RESERVATION_REMINDER", "reservation.reminder_start", reservation.getReference());
    }

    /** 13.2 : rappel quelques heures avant le retour. */
    void returnReminder(Reservation reservation) {
        toClient(reservation, "RESERVATION_REMINDER", "reservation.reminder_return", reservation.getReference());
    }

    /** 13.2 : relance d'une commission espèces restée due. */
    void commissionReminder(Reservation reservation, long commission) {
        send(
                parkings.ownerOf(reservation.getParkingId()),
                "COMMISSION_REMINDER",
                "reservation.commission_reminder",
                "/espace/finances",
                amount(commission),
                reservation.getReference());
    }

    private void toClient(Reservation reservation, String type, String key, Object... arguments) {
        send(reservation.getClientId(), type, key, "/mes-reservations/" + reservation.getId(), arguments);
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

    private static String amount(long value) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value) + " FCFA";
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
