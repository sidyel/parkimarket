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
import sn.parkimarket.rental.domain.ReservationExtension;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** Messages aux clients et aux établissements au fil d'une réservation (13.2). */
@Component
@RequiredArgsConstructor
class ReservationNotices {

    private static final String STAFF_LINK = "/espace/reservations";

    private final NotificationService notifications;
    private final UserService users;
    private final ParkingAccess parkings;
    private final ContactChannels contacts;
    private final MessageSource messages;

    /**
     * 13.2 : la réservation arrive chez l'établissement, à la création ou après le paiement en ligne. En
     * confirmation manuelle il doit répondre (application et SMS) ; en automatique elle est déjà confirmée.
     */
    void received(Reservation reservation) {
        if (reservation.getStatus() == ReservationStatus.EN_ATTENTE_CONFIRMATION) {
            parkings.staffOf(reservation.getParkingId())
                    .forEach(person -> send(
                            person,
                            "RESERVATION_TO_CONFIRM",
                            "reservation.to_confirm",
                            STAFF_LINK,
                            Channels.SMS_ONLY,
                            reservation.getReference()));
        } else if (reservation.getStatus() == ReservationStatus.CONFIRMEE) {
            toClient(reservation, "RESERVATION_CONFIRMED", "reservation.confirmed", reservation.getReference());
            toStaff(reservation, "RESERVATION_CONFIRMED", "reservation.confirmed_staff");
        }
    }

    /** 13.2 : paiement en ligne reçu, au client et à l'établissement, application et e-mail. */
    void paid(Reservation reservation) {
        String paid = amount(reservation.getOnlineAmount());
        send(
                reservation.getClientId(),
                "PAYMENT_RECEIVED",
                "payment.received",
                "/mes-reservations/" + reservation.getId(),
                Channels.EMAIL_ONLY,
                paid,
                reservation.getReference());
        parkings.staffOf(reservation.getParkingId())
                .forEach(person -> send(
                        person,
                        "PAYMENT_RECEIVED",
                        "payment.received_staff",
                        STAFF_LINK,
                        Channels.EMAIL_ONLY,
                        paid,
                        reservation.getReference()));
    }

    void accepted(Reservation reservation) {
        toClient(reservation, "RESERVATION_ACCEPTED", "reservation.accepted", reservation.getReference());
        toStaff(reservation, "RESERVATION_ACCEPTED", "reservation.accepted_staff");
    }

    void refused(Reservation reservation) {
        toClient(reservation, "RESERVATION_REFUSED", "reservation.refused", reservation.getReference());
        toStaff(reservation, "RESERVATION_REFUSED", "reservation.refused_staff");
    }

    void unanswered(Reservation reservation) {
        toClient(reservation, "RESERVATION_UNANSWERED", "reservation.unanswered", reservation.getReference());
        toStaff(reservation, "RESERVATION_UNANSWERED", "reservation.unanswered_staff");
    }

    /** 9.3 : le client annule, l'établissement est prévenu. */
    void cancelledByClient(Reservation reservation, long refunded) {
        toClient(
                reservation,
                "RESERVATION_CANCELLED",
                "reservation.cancelled_client",
                reservation.getReference(),
                amount(refunded));
        toStaff(reservation, "RESERVATION_CANCELLED", "reservation.cancelled_by_client");
    }

    /** RG-20 : l'établissement annule, le client est remboursé à 100 %. */
    void cancelledByParking(Reservation reservation, long refunded) {
        toClient(
                reservation,
                "RESERVATION_CANCELLED",
                "reservation.cancelled_parking",
                reservation.getReference(),
                amount(refunded));
        toStaff(reservation, "RESERVATION_CANCELLED", "reservation.cancelled_parking_staff");
    }

    /** RG-21 : annulée après encaissement en espèces, le client doit récupérer son argent auprès de l'établissement. */
    void cashToReturn(Reservation reservation, long amount) {
        toClient(
                reservation,
                "CASH_TO_RETURN",
                "reservation.cash_to_return",
                reservation.getReference(),
                amount(amount));
    }

    /** 8.4 : le client est prévenu de son absence, de ce qui lui est remboursé et gardé, et de l'heure limite. */
    void noShow(Reservation reservation, long refunded, long kept, java.time.Instant until) {
        sendWithBody(
                reservation.getClientId(),
                "NO_SHOW_DECLARED",
                "reservation.no_show",
                "/mes-reservations/" + reservation.getId(),
                reservation.getReference(),
                amount(refunded),
                amount(kept),
                sn.parkimarket.sale.application.SaleNotices.date(until));
    }

    /** 9.6 : l'établissement est prévenu (application et SMS) qu'une location restée confirmée est à trancher. */
    void unfinished(Reservation reservation) {
        parkings.staffOf(reservation.getParkingId())
                .forEach(person -> sendWithBody(
                        person, "RENTAL_UNFINISHED", "reservation.unfinished", STAFF_LINK, reservation.getReference()));
    }

    /** 9.6 : la décision de l'administrateur sur une location restée confirmée, aux deux parties. */
    void unfinishedDecided(Reservation reservation, String label) {
        sendWithBody(
                reservation.getClientId(),
                "RENTAL_UNFINISHED_DECIDED",
                "reservation.unfinished_decided",
                "/mes-reservations/" + reservation.getId(),
                reservation.getReference(),
                label);
        parkings.staffOf(reservation.getParkingId())
                .forEach(person -> sendWithBody(
                        person,
                        "RENTAL_UNFINISHED_DECIDED",
                        "reservation.unfinished_decided",
                        STAFF_LINK,
                        reservation.getReference(),
                        label));
    }

    /** 8.4 : le client conteste, l'établissement est prévenu. */
    void noShowContested(Reservation reservation) {
        parkings.staffOf(reservation.getParkingId())
                .forEach(person -> sendWithBody(
                        person,
                        "NO_SHOW_CONTESTED",
                        "reservation.no_show_contested",
                        STAFF_LINK,
                        reservation.getReference()));
    }

    /** 8.4 : la décision de l'administrateur sur une absence contestée, aux deux parties. */
    void noShowDecided(Reservation reservation, String label) {
        sendWithBody(
                reservation.getClientId(),
                "NO_SHOW_DECIDED",
                "reservation.no_show_decided",
                "/mes-reservations/" + reservation.getId(),
                reservation.getReference(),
                label);
        parkings.staffOf(reservation.getParkingId())
                .forEach(person -> sendWithBody(
                        person,
                        "NO_SHOW_DECIDED",
                        "reservation.no_show_decided",
                        STAFF_LINK,
                        reservation.getReference(),
                        label));
    }

    /** F-PRO-33 : une part de la caution est retenue pour des frais. */
    void depositWithheld(Reservation reservation, long returned, long withheld) {
        toClient(
                reservation,
                "DEPOSIT_WITHHELD",
                "reservation.deposit_withheld",
                amount(returned),
                amount(withheld),
                reservation.getReference());
    }

    /** F-CLI-54 : un litige est ouvert, l'autre partie est prévenue. */
    void disputeOpened(Reservation reservation, boolean byClient) {
        if (byClient) {
            toStaff(reservation, "RENTAL_DISPUTE_OPENED", "reservation.dispute_opened");
        } else {
            toClient(reservation, "RENTAL_DISPUTE_OPENED", "reservation.dispute_opened", reservation.getReference());
        }
    }

    /** F-ADM-40 : la décision de l'administrateur, aux deux parties. */
    void disputeDecided(Reservation reservation, String decision) {
        toClient(reservation, "RENTAL_DISPUTE_DECIDED", "reservation.dispute_decided", reservation.getReference());
        toStaff(reservation, "RENTAL_DISPUTE_DECIDED", "reservation.dispute_decided");
    }

    /** F-PRO-33, RG-17 : des frais sont à payer en ligne. */
    void feesToPay(Reservation reservation, long total) {
        toClient(
                reservation,
                "RETURN_FEES_TO_PAY",
                "reservation.fees_to_pay",
                amount(total),
                reservation.getReference());
    }

    /** F-PRO-33 : le client apprend que sa caution est rendue (ou ce qui a été retenu). */
    void depositReturned(Reservation reservation) {
        toClient(
                reservation,
                "DEPOSIT_RETURNED",
                "reservation.deposit_returned",
                amount(reservation.getDepositAmount() - reservation.getDepositWithheld()),
                reservation.getReference());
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

    /** F-CLI-28 : l'état des lieux de départ est disponible, le client peut le consulter et le signer. */
    void inspectionToSign(Reservation reservation) {
        toClient(reservation, "INSPECTION_TO_SIGN", "reservation.inspection_to_sign", reservation.getReference());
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

    /** F-CLI-27 : le client demande à prolonger ; l'établissement doit répondre (application et SMS). */
    void extensionRequested(Reservation reservation, ReservationExtension extension) {
        parkings.staffOf(reservation.getParkingId())
                .forEach(person -> send(
                        person,
                        "EXTENSION_REQUESTED",
                        "reservation.extension_requested",
                        STAFF_LINK,
                        Channels.SMS_ONLY,
                        reservation.getReference(),
                        amount(extension.getSupplement())));
    }

    /** F-CLI-27 : réponse de l'établissement. Acceptée en ligne : le client doit payer avant l'heure limite. */
    void extensionAnswered(Reservation reservation, ReservationExtension extension) {
        switch (extension.getStatus()) {
            case A_PAYER ->
                toClient(
                        reservation,
                        "EXTENSION_TO_PAY",
                        "reservation.extension_to_pay",
                        reservation.getReference(),
                        amount(extension.getSupplement()));
            case APPLIQUEE ->
                toClient(
                        reservation,
                        "EXTENSION_ACCEPTED",
                        "reservation.extension_accepted",
                        reservation.getReference());
            case REFUSEE ->
                toClient(reservation, "EXTENSION_REFUSED", "reservation.extension_refused", reservation.getReference());
            case EXPIREE -> {
                toClient(reservation, "EXTENSION_EXPIRED", "reservation.extension_expired", reservation.getReference());
                toStaff(reservation, "EXTENSION_EXPIRED", "reservation.extension_expired_staff");
            }
            case NON_PAYEE ->
                toClient(reservation, "EXTENSION_UNPAID", "reservation.extension_unpaid", reservation.getReference());
            default -> {}
        }
    }

    /** F-CLI-27 : le supplément en ligne est payé, la prolongation est en vigueur. */
    void extensionPaid(Reservation reservation, ReservationExtension extension) {
        toClient(reservation, "EXTENSION_ACCEPTED", "reservation.extension_accepted", reservation.getReference());
        toStaff(reservation, "EXTENSION_PAID", "reservation.extension_paid_staff");
    }

    private void toStaff(Reservation reservation, String type, String key) {
        parkings.staffOf(reservation.getParkingId())
                .forEach(person -> send(person, type, key, STAFF_LINK, reservation.getReference()));
    }

    private void toClient(Reservation reservation, String type, String key, Object... arguments) {
        send(reservation.getClientId(), type, key, "/mes-reservations/" + reservation.getId(), arguments);
    }

    /** Canaux de 13.2 en plus de l'application ; les préférences de la personne s'appliquent ensuite. */
    private enum Channels {
        ALL,
        SMS_ONLY,
        EMAIL_ONLY
    }

    private void send(UUID userId, String type, String key, String link, Object... arguments) {
        send(userId, type, key, link, Channels.ALL, arguments);
    }

    private void send(UUID userId, String type, String key, String link, Channels channels, Object... arguments) {
        User user = users.findById(userId).orElseThrow();
        notifications.send(new Notice(
                user.getId(),
                type,
                text(key + ".title"),
                text(key + ".detail", arguments),
                link,
                channels == Channels.SMS_ONLY
                        ? null
                        : contacts.verifiedEmail(user).orElse(null),
                channels == Channels.EMAIL_ONLY
                        ? null
                        : contacts.smsNumber(user).orElse(null),
                text(key + ".body")));
    }

    /** Comme {@code send}, mais le SMS porte lui aussi les valeurs (montants, heure limite). */
    private void sendWithBody(UUID userId, String type, String key, String link, Object... arguments) {
        User user = users.findById(userId).orElseThrow();
        notifications.send(new Notice(
                user.getId(),
                type,
                text(key + ".title"),
                text(key + ".detail", arguments),
                link,
                contacts.verifiedEmail(user).orElse(null),
                contacts.smsNumber(user).orElse(null),
                text(key + ".body", arguments)));
    }

    private static String amount(long value) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value) + " FCFA";
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
