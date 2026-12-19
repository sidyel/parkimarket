package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.auth.application.OtpException;
import sn.parkimarket.auth.application.OtpService;
import sn.parkimarket.auth.domain.OtpChannel;
import sn.parkimarket.auth.domain.OtpPurpose;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.image.ImageSanitizer;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.notification.application.OtpNotifier;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.rental.domain.Inspection;
import sn.parkimarket.rental.domain.InspectionAuthor;
import sn.parkimarket.rental.domain.InspectionPhoto;
import sn.parkimarket.rental.domain.InspectionType;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.InspectionPhotoRepository;
import sn.parkimarket.rental.infrastructure.InspectionRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.UserService;

/**
 * F-PRO-32, F-CLI-28 : l'état des lieux de départ enrichit « Véhicule remis » : la remise et le constat se font
 * ensemble, ou pas du tout. Le client signe ensuite depuis son téléphone (case à cocher et code envoyé par SMS) ;
 * sans signature, rien n'est bloqué.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class InspectionService {

    public static final String PHOTOS_MISSING = "INSPECTION_PHOTOS_MISSING";
    public static final String PHOTOS_TOO_MANY = "INSPECTION_PHOTOS_TOO_MANY";
    public static final String INVALID_FIGURES = "INSPECTION_INVALID_FIGURES";
    public static final String ALREADY_DONE = "INSPECTION_ALREADY_DONE";
    public static final String NOT_SIGNABLE = "INSPECTION_NOT_SIGNABLE";
    public static final String NOT_ACCEPTED = "INSPECTION_SIGNATURE_NOT_ACCEPTED";

    /** Ce que l'établissement saisit au départ. */
    public record Input(
            Integer mileage,
            Integer fuelLevel,
            String notes,
            List<String> damages,
            List<byte[]> photos,
            boolean depositReceived) {}

    /** Un état des lieux et ses photos privées. */
    public record View(Inspection inspection, List<String> photoIds, List<String> clientPhotoIds, boolean signable) {}

    private final ReservationRepository reservations;
    private final InspectionRepository inspections;
    private final InspectionPhotoRepository photos;
    private final OwnerReservationService owner;
    private final ParkingAccess parkings;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;
    private final SettingService settings;
    private final OtpService otp;
    private final OtpNotifier otpNotifier;
    private final ContactChannels contacts;
    private final UserService users;
    private final ReservationNotices notices;
    private final Clock clock;

    /** « Véhicule remis » avec son état des lieux : tout est enregistré ensemble. */
    public View checkIn(UUID userId, UUID reservationId, Input input) {
        // La remise d'abord : elle refuse un étranger, une identité non validée ou un mauvais statut, avant tout
        // fichier.
        Reservation reservation = owner.handOver(userId, reservationId);
        validate(input);
        if (inspections
                .findByReservationIdAndType(reservationId, InspectionType.DEPART)
                .isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, ALREADY_DONE, "L'état des lieux de départ existe déjà.");
        }
        var now = clock.instant();
        Inspection inspection = inspections.saveAndFlush(new Inspection(
                reservationId,
                InspectionType.DEPART,
                input.mileage(),
                input.fuelLevel(),
                blankToNull(input.notes()),
                clean(input.damages()),
                userId,
                now,
                now.plus(Duration.ofHours(settings.getInt("inspection.signature_hours")))));
        List<String> stored =
                store(reservationId, inspection.getId(), input.photos(), InspectionAuthor.ETABLISSEMENT, 0);
        if (input.depositReceived()) {
            // F-PRO-32 : la caution se note en même temps que la remise.
            owner.depositReceived(userId, reservationId);
        }
        notices.inspectionToSign(reservation);
        return new View(inspection, stored, List.of(), inspection.canBeSigned(now));
    }

    /** Nettoie et range des photos privées ; le fichier est retiré si la transaction échoue. */
    private List<String> store(
            UUID reservationId, UUID inspectionId, List<byte[]> contents, InspectionAuthor author, int first) {
        List<String> stored = new ArrayList<>();
        int position = first;
        for (byte[] content : contents) {
            var photo = sanitizer.process(
                    content,
                    new ImageSanitizer.Limits(
                            settings.getInt("files.photo.max_bytes"),
                            settings.getInt("files.photo.max_pixels"),
                            settings.getInt("files.vehicle.max_side")));
            FileType type = FileType.valueOf(photo.type().name());
            String id = storage.upload(Folders.inspections(reservationId), photo.content(), type, Visibility.PRIVATE);
            Uploads.afterRollback(() -> storage.delete(id, type, Visibility.PRIVATE));
            photos.save(new InspectionPhoto(inspectionId, id, position++, author));
            stored.add(id);
        }
        return stored;
    }

    /** F-PRO-33 : l'état des lieux de retour ; les photos sont facultatives. Appelé par le retour du véhicule. */
    public Inspection recordReturn(UUID userId, Reservation reservation, Input input, int mileage, int fuelLevel) {
        var now = clock.instant();
        if (input.photos().size() > settings.getInt("inspection.max_photos")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, PHOTOS_TOO_MANY, "Trop de photos pour un état des lieux.");
        }
        Inspection inspection = inspections.saveAndFlush(new Inspection(
                reservation.getId(),
                InspectionType.RETOUR,
                mileage,
                fuelLevel,
                blankToNull(input.notes()),
                clean(input.damages()),
                userId,
                now,
                now.plus(Duration.ofHours(settings.getInt("inspection.signature_hours")))));
        store(reservation.getId(), inspection.getId(), input.photos(), InspectionAuthor.ETABLISSEMENT, 0);
        return inspection;
    }

    private void validate(Input input) {
        if (input.mileage() == null
                || input.fuelLevel() == null
                || input.mileage() < 0
                || input.fuelLevel() < 0
                || input.fuelLevel() > Inspection.MAX_FUEL) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, INVALID_FIGURES, "Kilométrage ou niveau de carburant invalide.");
        }
        int count = input.photos().size();
        if (count < settings.getInt("inspection.min_photos")) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    PHOTOS_MISSING,
                    "Ajoutez au moins " + settings.getInt("inspection.min_photos") + " photos du véhicule.");
        }
        if (count > settings.getInt("inspection.max_photos")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, PHOTOS_TOO_MANY, "Trop de photos pour un état des lieux.");
        }
    }

    // ----- lecture -----

    /** Côté établissement : propriétaire ou gestionnaire. */
    @Transactional(readOnly = true)
    public List<View> forStaff(UUID userId, UUID reservationId) {
        Reservation reservation = find(reservationId);
        parkings.require(userId, reservation.getParkingId(), false);
        return views(reservation);
    }

    /** Côté client : seulement les siens. */
    @Transactional(readOnly = true)
    public List<View> forClient(UUID userId, UUID reservationId) {
        return views(ofClient(userId, reservationId));
    }

    /** F-ADM-40 : l'administrateur lit les états des lieux d'une réservation. */
    @Transactional(readOnly = true)
    public List<View> forAdmin(UUID reservationId) {
        return views(find(reservationId));
    }

    private List<View> views(Reservation reservation) {
        List<Inspection> list = inspections.findByReservationIdOrderByPerformedAt(reservation.getId());
        List<InspectionPhoto> all = photos.findByInspectionIdInOrderByPosition(
                list.stream().map(Inspection::getId).toList());
        var now = clock.instant();
        return list.stream()
                .map(i -> new View(
                        i,
                        ids(all, i, InspectionAuthor.ETABLISSEMENT),
                        ids(all, i, InspectionAuthor.CLIENT),
                        i.canBeSigned(now)))
                .toList();
    }

    private static List<String> ids(List<InspectionPhoto> all, Inspection inspection, InspectionAuthor author) {
        return all.stream()
                .filter(photo -> photo.getInspectionId().equals(inspection.getId()) && photo.getAuthor() == author)
                .map(InspectionPhoto::getFileId)
                .toList();
    }

    // ----- signature du client -----

    /** F-CLI-28 : envoie par SMS le code qui vaut signature. */
    public void requestSignatureCode(UUID clientId, UUID reservationId, InspectionType type, String ip) {
        Inspection inspection = signable(clientId, reservationId, type);
        var user = users.findById(clientId).orElseThrow();
        String phone = contacts.smsNumber(user)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT, NOT_SIGNABLE, "Aucun numéro de téléphone pour envoyer le code."));
        otp.issue(
                inspection.getId(),
                phone,
                ip,
                OtpChannel.SMS,
                OtpPurpose.SIGNATURE,
                (code, validity) -> otpNotifier.sendBySms(phone, code, validity));
    }

    /** Signature : case cochée et code reçu. Le client a 24 h (réglable) après l'état des lieux. */
    @Transactional(noRollbackFor = OtpException.class)
    public Inspection sign(
            UUID clientId, UUID reservationId, InspectionType type, boolean accepted, String code, String comment) {
        Inspection inspection = signable(clientId, reservationId, type);
        if (!accepted) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, NOT_ACCEPTED, "Cochez la case pour confirmer l'état des lieux.");
        }
        otp.verify(inspection.getId(), OtpPurpose.SIGNATURE, code);
        inspection.sign(clock.instant(), comment);
        return inspection;
    }

    /** F-CLI-28 : le client ajoute ses propres photos tant qu'il peut signer (même stockage privé). */
    public List<String> addClientPhotos(UUID clientId, UUID reservationId, InspectionType type, List<byte[]> contents) {
        Inspection inspection = signable(clientId, reservationId, type);
        long existing = photos.findByInspectionIdInOrderByPosition(List.of(inspection.getId())).stream()
                .filter(photo -> photo.getAuthor() == InspectionAuthor.CLIENT)
                .count();
        if (contents.isEmpty() || existing + contents.size() > settings.getInt("inspection.client_max_photos")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, PHOTOS_TOO_MANY, "Nombre de photos invalide.");
        }
        return store(reservationId, inspection.getId(), contents, InspectionAuthor.CLIENT, 100 + (int) existing);
    }

    private Inspection signable(UUID clientId, UUID reservationId, InspectionType type) {
        ofClient(clientId, reservationId);
        Inspection inspection = inspections
                .findByReservationIdAndType(reservationId, type)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (!inspection.canBeSigned(clock.instant())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_SIGNABLE, "Cet état des lieux est déjà signé ou le délai est passé.");
        }
        return inspection;
    }

    private Reservation ofClient(UUID clientId, UUID reservationId) {
        return reservations
                .findById(reservationId)
                .filter(reservation -> reservation.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    private Reservation find(UUID reservationId) {
        return reservations
                .findById(reservationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    private static String blankToNull(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }

    private static List<String> clean(List<String> damages) {
        return damages == null
                ? List.of()
                : damages.stream()
                        .filter(damage -> damage != null && !damage.isBlank())
                        .map(String::strip)
                        .toList();
    }
}
