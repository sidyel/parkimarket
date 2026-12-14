package sn.parkimarket.parking.application;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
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

    private static final List<DocumentType> REQUIRED =
            List.of(DocumentType.NINEA, DocumentType.RCCM, DocumentType.CNI_GERANT);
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
        long pending = parkings.countByOwnerIdAndStatusAndDeletedAtIsNull(ownerId, ParkingStatus.EN_ATTENTE_VALIDATION);
        if (pending >= settings.getInt("establishments.max_pending")) {
            throw limit("Vous avez déjà trop de demandes en attente.");
        }
        String phone = PhoneNumber.parse(data.phone())
                .orElseThrow(() -> invalid("phone"))
                .e164();
        requireLocation(data.cityId(), data.districtId());
        String name = data.name().strip();
        String description = data.description();
        Parking parking = Parking.builder()
                .ownerId(ownerId)
                .type(data.type())
                .name(name)
                .slug(freeSlug(name))
                .description(description == null || description.isBlank() ? null : description.strip())
                .ninea(data.ninea().strip())
                .rccm(data.rccm().strip())
                .phone(phone)
                .address(data.address().strip())
                .cityId(data.cityId())
                .districtId(data.districtId())
                .latitude(data.latitude())
                .longitude(data.longitude())
                .build();
        return dossier(parkings.saveAndFlush(parking));
    }

    /** Une pièce du même type remplace la précédente, sauf « autre ». */
    public Dossier addDocument(UUID ownerId, UUID id, DocumentType type, byte[] content) {
        Parking parking = owned(ownerId, id);
        if (!parking.acceptsDocuments()) {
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

    private Dossier dossier(Parking parking) {
        List<ParkingDocument> current = documents.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(parking.getId());
        List<DocumentType> missing = new ArrayList<>(REQUIRED);
        current.forEach(document -> missing.remove(document.getType()));
        return new Dossier(
                parking,
                current,
                photos.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(parking.getId()),
                List.copyOf(missing));
    }

    private Parking owned(UUID ownerId, UUID id) {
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
