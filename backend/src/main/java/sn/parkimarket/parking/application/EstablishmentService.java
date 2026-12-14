package sn.parkimarket.parking.application;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.image.ImageSanitizer;
import sn.parkimarket.common.phone.PhoneNumber;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.common.text.Slugs;
import sn.parkimarket.parking.domain.DocumentType;
import sn.parkimarket.parking.domain.EstablishmentType;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingDocument;
import sn.parkimarket.parking.domain.ParkingPhoto;
import sn.parkimarket.parking.domain.ParkingStatus;
import sn.parkimarket.parking.infrastructure.ParkingDocumentRepository;
import sn.parkimarket.parking.infrastructure.ParkingPhotoRepository;
import sn.parkimarket.parking.infrastructure.ParkingRepository;
import sn.parkimarket.user.application.UserService;

/**
 * Demande d'établissement et pièces du dossier (F-PRO-01, F-PRO-03). Un propriétaire ne voit que ses
 * établissements : celui d'un autre est « introuvable » (SEC-03).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class EstablishmentService {

    public static final String UNSUPPORTED_DOCUMENT = "UNSUPPORTED_DOCUMENT";
    public static final String LIMIT_REACHED = "LIMIT_REACHED";
    public static final String LOCKED = "ESTABLISHMENT_LOCKED";
    public static final String INCOMPLETE = "DOSSIER_INCOMPLETE";

    /** Seule la pièce du gérant est obligatoire ; NINEA et RCCM renforcent la confiance. */
    private static final List<DocumentType> REQUIRED = List.of(DocumentType.CNI_GERANT);

    private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final ParkingRepository parkings;
    private final ParkingDocumentRepository documents;
    private final ParkingPhotoRepository photos;
    private final ReferentialService referentials;
    private final SettingService settings;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;
    private final AuditService audit;
    private final Clock clock;
    private final UserService users;

    /** @param missing pièces obligatoires pas encore déposées */
    public record Dossier(
            Parking parking, List<ParkingDocument> documents, List<ParkingPhoto> photos, List<DocumentType> missing) {}

    public record DocumentFile(String name, String contentType, byte[] content) {}

    private record Checked(FileType type, byte[] content) {}

    @Transactional(readOnly = true)
    public List<Dossier> mine(UUID ownerId) {
        return parkings.findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(ownerId).stream()
                .map(this::dossier)
                .toList();
    }

    @Transactional(readOnly = true)
    public Dossier get(UUID ownerId, UUID id) {
        return dossier(owned(ownerId, id));
    }

    public Dossier request(UUID ownerId, NewEstablishment data) {
        // Les vendeurs internationaux s'inscrivent au lot 8.
        if (data.type() == EstablishmentType.VENDEUR_INTERNATIONAL) {
            throw invalid("type");
        }
        requireRoomForPending(ownerId);
        Parking.Details details = details(ownerId, data);
        Parking parking = Parking.builder()
                .ownerId(ownerId)
                .type(details.type())
                .name(details.name())
                .slug(freeSlug(details.name()))
                .description(details.description())
                .ninea(details.ninea())
                .rccm(details.rccm())
                .phone(details.phone())
                .address(details.address())
                .cityId(details.cityId())
                .districtId(details.districtId())
                .latitude(details.latitude())
                .longitude(details.longitude())
                .submittedAt(clock.instant())
                .build();
        return dossier(parkings.saveAndFlush(parking));
    }

    /** Correction d'un dossier refusé, avant de le renvoyer. */
    public Dossier correct(UUID ownerId, UUID id, NewEstablishment data) {
        Parking parking = owned(ownerId, id);
        // Les vendeurs internationaux s'inscrivent au lot 8.
        if (data.type() == EstablishmentType.VENDEUR_INTERNATIONAL) {
            throw invalid("type");
        }
        if (parking.getStatus() != ParkingStatus.REFUSE) {
            throw locked();
        }
        parking.correct(details(ownerId, data));
        return dossier(parkings.saveAndFlush(parking));
    }

    /** 9.6 : un dossier refusé repart en validation, complet. */
    public Dossier resubmit(UUID ownerId, UUID id) {
        Parking parking = owned(ownerId, id);
        if (parking.getStatus() != ParkingStatus.REFUSE) {
            throw locked();
        }
        requireRoomForPending(ownerId);
        if (!dossier(parking).missing().isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, INCOMPLETE, "Le dossier est incomplet.");
        }
        parking.resubmit(clock.instant());
        return dossier(parkings.saveAndFlush(parking));
    }

    public void removeDocument(UUID ownerId, UUID id, UUID documentId, String ip) {
        Parking parking = owned(ownerId, id);
        ParkingDocument removed = documents.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(id).stream()
                .filter(document -> document.getId().equals(documentId))
                .findFirst()
                .orElseThrow(EstablishmentService::notFound);
        // La pièce du gérant d'un établissement validé se remplace, elle ne se retire pas.
        if (!parking.acceptsDocument(removed.getType())
                || removed.getType() == DocumentType.CNI_GERANT && parking.getStatus() == ParkingStatus.VALIDE) {
            throw locked();
        }
        removed.replace(clock.instant());
        documentsChanged(parking, removed.getType(), ip);
    }

    /** Une pièce du même type remplace la précédente, sauf « autre ». */
    public Dossier addDocument(UUID ownerId, UUID id, DocumentType type, byte[] content, String ip) {
        Parking parking = owned(ownerId, id);
        if (!parking.acceptsDocument(type)) {
            throw locked();
        }
        if (documents.countByParkingId(id) >= settings.getInt("files.document.max_count")) {
            throw limit("Trop de documents déposés. Contactez l'assistance.");
        }
        Checked checked = check(content);
        String publicId = storage.upload(
                Folders.establishmentDocuments(id), checked.content(), checked.type(), Visibility.PRIVATE);
        Uploads.afterRollback(() -> storage.delete(publicId, checked.type(), Visibility.PRIVATE));
        if (type != DocumentType.AUTRE) {
            documents.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(id).stream()
                    .filter(document -> document.getType() == type)
                    .forEach(document -> document.replace(clock.instant()));
        }
        documents.saveAndFlush(
                new ParkingDocument(id, type, publicId, checked.type().getContentType()));
        documentsChanged(parking, type, ip);
        return dossier(parking);
    }

    public Dossier addPhoto(UUID ownerId, UUID id, byte[] content) {
        Parking parking = owned(ownerId, id);
        if (!parking.acceptsPhotos()) {
            throw locked();
        }
        if (photos.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(id).size()
                >= settings.getInt("files.establishment.max_photos")) {
            throw limit("Nombre maximal de photos atteint.");
        }
        ImageSanitizer.Photo photo = sanitizer.process(
                content,
                new ImageSanitizer.Limits(
                        settings.getInt("files.photo.max_bytes"),
                        settings.getInt("files.photo.max_pixels"),
                        settings.getInt("files.establishment.max_side")));
        FileType type = FileType.valueOf(photo.type().name());
        String publicId = storage.upload(Folders.establishment(id), photo.content(), type, Visibility.PUBLIC);
        Uploads.afterRollback(() -> storage.delete(publicId, type, Visibility.PUBLIC));
        photos.saveAndFlush(new ParkingPhoto(id, publicId));
        return dossier(parking);
    }

    public void removePhoto(UUID ownerId, UUID id, UUID photoId) {
        if (!owned(ownerId, id).acceptsPhotos()) {
            throw locked();
        }
        photos.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(id).stream()
                .filter(photo -> photo.getId().equals(photoId))
                .findFirst()
                .orElseThrow(EstablishmentService::notFound)
                .delete(clock.instant());
    }

    /** F-PRO-12, SEC-06 : le propriétaire pour les siens. Chaque consultation est journalisée. */
    public DocumentFile ownDocument(UUID ownerId, UUID id, UUID documentId, String ip) {
        owned(ownerId, id);
        return read(id, documentId, ip);
    }

    /** L'administrateur voit toutes les pièces ; le contrôle du rôle est fait par le contrôleur. */
    public DocumentFile documentForAdmin(UUID id, UUID documentId, String ip) {
        parkings.findByIdAndDeletedAtIsNull(id).orElseThrow(EstablishmentService::notFound);
        return read(id, documentId, ip);
    }

    private DocumentFile read(UUID parkingId, UUID documentId, String ip) {
        ParkingDocument document = documents
                .findById(documentId)
                .filter(found -> found.getParkingId().equals(parkingId))
                .orElseThrow(EstablishmentService::notFound);
        FileType type = FileType.ofContentType(document.getContentType());
        byte[] content = storage.download(
                document.getPublicId(), type, Duration.ofSeconds(settings.getInt("files.document.link_seconds")));
        audit.record("DOCUMENT_VIEWED", "PARKING_DOCUMENT", documentId, null, null, ip);
        String name = document.getType().name().toLowerCase(Locale.ROOT) + "." + type.getExtension();
        return new DocumentFile(name, type.getContentType(), content);
    }

    /** SEC-06 : le type vient du contenu ; les images sont réencodées sans métadonnées. */
    private Checked check(byte[] content) {
        int maxBytes = settings.getInt("files.document.max_bytes");
        if (content.length > maxBytes) {
            throw new ApiException(
                    HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE, "Ce document est trop lourd.");
        }
        if (content.length > PDF_SIGNATURE.length
                && Arrays.equals(content, 0, PDF_SIGNATURE.length, PDF_SIGNATURE, 0, PDF_SIGNATURE.length)) {
            return new Checked(FileType.PDF, content);
        }
        try {
            ImageSanitizer.Photo photo = sanitizer.process(
                    content,
                    new ImageSanitizer.Limits(
                            maxBytes,
                            settings.getInt("files.photo.max_pixels"),
                            settings.getInt("files.document.max_side")));
            return new Checked(FileType.valueOf(photo.type().name()), photo.content());
        } catch (ApiException ex) {
            if (ErrorCode.UNSUPPORTED_PHOTO.equals(ex.getCode())) {
                throw new ApiException(
                        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        UNSUPPORTED_DOCUMENT,
                        "Choisissez un document au format PDF, JPEG ou PNG.");
            }
            throw ex;
        }
    }

    /** À défaut de numéro propre à l'établissement, celui du compte. */
    private String phoneOf(UUID ownerId, NewEstablishment data) {
        String given = optional(data.phone());
        return given != null ? given : users.findById(ownerId).orElseThrow().getPhone();
    }

    private static String optional(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private void documentsChanged(Parking parking, DocumentType type, String ip) {
        parking.dossierChanged(clock.instant());
        if (type.supportsBadge()) {
            proofChanged(parking, ip);
        } else if (type == DocumentType.CNI_GERANT) {
            parking.managerIdChanged(clock.instant());
        }
    }

    /** Retrait automatique du badge, journalisé (F-ADM-11). */
    void proofChanged(Parking parking, String ip) {
        documents.flush();
        if (parking.proofChanged(badgeReady(dossier(parking)), clock.instant())) {
            audit.record(
                    "ESTABLISHMENT_BADGE_REMOVED_AUTOMATICALLY",
                    "PARKING",
                    parking.getId(),
                    null,
                    Map.of("verified", false),
                    ip);
        }
    }

    /** Critères du badge : les deux numéros et les deux pièces. */
    public static boolean badgeReady(Dossier dossier) {
        return dossier.parking().getNinea() != null
                && dossier.parking().getRccm() != null
                && dossier.documents().stream()
                                .map(ParkingDocument::getType)
                                .filter(DocumentType::supportsBadge)
                                .distinct()
                                .count()
                        == 2;
    }

    private void requireRoomForPending(UUID ownerId) {
        long pending = parkings.countByOwnerIdAndStatusAndDeletedAtIsNull(ownerId, ParkingStatus.EN_ATTENTE_VALIDATION);
        if (pending >= settings.getInt("establishments.max_pending")) {
            throw limit("Vous avez déjà trop de demandes en attente.");
        }
    }

    Parking.Details details(UUID ownerId, NewEstablishment data) {
        String phone = PhoneNumber.parse(phoneOf(ownerId, data))
                .orElseThrow(() -> invalid("phone"))
                .e164();
        requireLocation(data.cityId(), data.districtId());
        String description = data.description();
        return new Parking.Details(
                data.type(),
                data.name().strip(),
                description == null || description.isBlank() ? null : description.strip(),
                optional(data.ninea()),
                optional(data.rccm()),
                phone,
                optional(data.address()),
                data.cityId(),
                data.districtId(),
                data.latitude(),
                data.longitude());
    }

    private void requireLocation(UUID cityId, UUID districtId) {
        if (referentials.list(ReferentialType.CITIES, null).stream()
                .noneMatch(item -> item.getId().equals(cityId))) {
            throw invalid("cityId");
        }
        if (districtId != null
                && referentials.list(ReferentialType.DISTRICTS, cityId).stream()
                        .noneMatch(item -> item.getId().equals(districtId))) {
            throw invalid("districtId");
        }
    }

    private String freeSlug(String name) {
        String base = Slugs.of(name);
        if (base.isEmpty()) {
            throw invalid("name");
        }
        String slug = base;
        for (int suffix = 2; parkings.existsBySlug(slug); suffix++) {
            slug = base + "-" + suffix;
        }
        return slug;
    }

    Dossier dossier(Parking parking) {
        List<ParkingDocument> current = documents.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(parking.getId());
        List<DocumentType> missing = new ArrayList<>(REQUIRED);
        current.forEach(document -> missing.remove(document.getType()));
        return new Dossier(
                parking,
                current,
                photos.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(parking.getId()),
                List.copyOf(missing));
    }

    Parking owned(UUID ownerId, UUID id) {
        return parkings.findByIdAndDeletedAtIsNull(id)
                .filter(parking -> parking.getOwnerId().equals(ownerId))
                .orElseThrow(EstablishmentService::notFound);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }

    private static ApiException invalid(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Valeur invalide : " + field + ".");
    }

    private static ApiException limit(String detail) {
        return new ApiException(HttpStatus.CONFLICT, LIMIT_REACHED, detail);
    }

    private static ApiException locked() {
        return new ApiException(
                HttpStatus.CONFLICT, LOCKED, "Le statut de l'établissement ne permet pas cette modification.");
    }
}
