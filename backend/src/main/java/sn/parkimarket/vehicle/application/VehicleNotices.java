package sn.parkimarket.vehicle.application;

import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Component;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehicleDocument;

/** 13.2 : un document refusé est signalé au propriétaire ; comme pour un établissement, sans le motif par SMS. */
@Component
@RequiredArgsConstructor
class VehicleNotices {

    private final NotificationService notifications;
    private final ParkingAccess parkings;
    private final UserService users;
    private final ContactChannels contacts;
    private final MessageSource messages;

    void documentRejected(Vehicle vehicle, VehicleDocument document) {
        User owner = users.findById(parkings.ownerOf(vehicle.getParkingId())).orElseThrow();
        String type = text("vehicle.document." + document.getType().name().toLowerCase(Locale.ROOT));
        String plate = vehicle.getPlateNumber() == null ? vehicle.getVin() : vehicle.getPlateNumber();
        // Le SMS ne dit rien du document ni du motif : tout est dans l'espace.
        String sms = text("vehicle.document.rejected.body");
        String body = text("vehicle.document.rejected.detail", type, plate) + " "
                + text("establishment.reason", document.getRejectionReason());
        notifications.send(new Notice(
                owner.getId(),
                "VEHICLE_DOCUMENT_REJECTED",
                text("vehicle.document.rejected.title"),
                body,
                "/espace/vehicules/" + vehicle.getId() + "?etape=details",
                contacts.verifiedEmail(owner).orElse(null),
                contacts.smsNumber(owner).orElse(null),
                sms));
    }

    /** F-PRO-13 : alerte 30 ou 7 jours avant l'expiration, par l'application et l'e-mail (13.2). */
    void documentExpiring(Vehicle vehicle, VehicleDocument document, long days) {
        send(vehicle, document, "VEHICLE_DOCUMENT_EXPIRING", "vehicle.document.expiring", String.valueOf(days));
    }

    /** F-PRO-13 : document expiré ; pour l'assurance, l'annonce de location est suspendue. */
    void documentExpired(Vehicle vehicle, VehicleDocument document, boolean suspends) {
        send(
                vehicle,
                document,
                "VEHICLE_DOCUMENT_EXPIRED",
                suspends ? "vehicle.document.expired_insurance" : "vehicle.document.expired",
                null);
    }

    private void send(Vehicle vehicle, VehicleDocument document, String type, String key, String days) {
        User owner = users.findById(parkings.ownerOf(vehicle.getParkingId())).orElseThrow();
        String name = text("vehicle.document." + document.getType().name().toLowerCase(Locale.ROOT));
        String plate = vehicle.getPlateNumber() == null ? vehicle.getVin() : vehicle.getPlateNumber();
        String detail = days == null ? text(key + ".detail", name, plate) : text(key + ".detail", name, plate, days);
        notifications.send(new Notice(
                owner.getId(),
                type,
                text(key + ".title"),
                detail,
                "/espace/vehicules/" + vehicle.getId() + "?etape=details",
                contacts.verifiedEmail(owner).orElse(null),
                null,
                detail));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
