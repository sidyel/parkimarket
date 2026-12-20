package sn.parkimarket.vehicle.application;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.image.DocumentSanitizer;
import sn.parkimarket.common.image.ImageSanitizer;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.vehicle.application.VehicleViews.View;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehicleDocument;
import sn.parkimarket.vehicle.domain.VehicleDocumentType;
import sn.parkimarket.vehicle.domain.VehiclePhoto;
import sn.parkimarket.vehicle.domain.VehicleStatus;
import sn.parkimarket.vehicle.infrastructure.VehicleDocumentRepository;
import sn.parkimarket.vehicle.infrastructure.VehiclePhotoRepository;
import sn.parkimarket.vehicle.infrastructure.VehicleRepository;

/** Véhicules d'un établissement, par son propriétaire (F-PRO-10, 11, 12, 14). Tout accès est contrôlé (SEC-03). */
@Service
@RequiredArgsConstructor
@Transactional
public class VehicleService {

    public static final String PLATE_TAKEN = "PLATE_TAKEN";
    public static final String VIN_TAKEN = "VIN_TAKEN";
    public static final String LIMIT_REACHED = "LIMIT_REACHED";
    public static final String INVALID_TRANSITION = "INVALID_STATUS_TRANSITION";

    private final VehicleRepository vehicles;
    private final VehiclePhotoRepository photos;
    private final VehicleDocumentRepository documents;
    private final DocumentExpiryService expiry;
    private final VehicleViews views;
    private final VehicleListings listings;
    private final ParkingAccess parkings;
    private final ReferentialService referentials;
    private final SettingService settings;
    private final ImageSanitizer images;
    private final DocumentSanitizer documentSanitizer;
    private final FileStorage storage;
    private final AuditService audit;
    private final Clock clock;

    public record DocumentFile(String name, String contentType, byte[] content) {}

    @Transactional(readOnly = true)
    public List<View> list(UUID ownerId, UUID parkingId) {
        parkings.require(ownerId, parkingId, false);
        return vehicles.findByParkingIdAndDeletedAtIsNullOrderByCreatedAtDesc(parkingId).stream()
                .map(views::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public View get(UUID ownerId, UUID id) {
        return views.of(owned(ownerId, id, false));
    }

    public View create(UUID ownerId, UUID parkingId, Vehicle.Details input) {
        parkings.require(ownerId, parkingId, true);
        Vehicle.Details details = completed(input, null);
        requireFree(details, null);
        Vehicle vehicle = apply(() -> new Vehicle(parkingId, details));
        return views.of(save(vehicle));
    }

    public View update(UUID ownerId, UUID id, Vehicle.Details input) {
        Vehicle vehicle = owned(ownerId, id, true);
        Vehicle.Details details = completed(input, vehicle);
        requireFree(details, id);
        listings.checkChange(vehicle, details);
        apply(() -> {
            vehicle.describe(details);
            return vehicle;
        });
        Vehicle saved = save(vehicle);
        listings.vehicleChanged(saved);
        return views.of(saved);
    }

    public View changeStatus(UUID ownerId, UUID id, VehicleStatus next) {
        Vehicle vehicle = owned(ownerId, id, true);
        // Remettre en vente un véhicule « vendu » : sa plaque a pu être reprise entre-temps.
        if (vehicle.getStatus() == VehicleStatus.VENDU && next != VehicleStatus.VENDU) {
            requireFree(vehicle.getPlateNumber(), vehicle.getVin(), id);
        }
        try {
            vehicle.changeStatus(next);
        } catch (IllegalStateException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT, INVALID_TRANSITION, "Cette action n'est pas possible dans ce statut.");
        }
        return views.of(save(vehicle));
    }

    /** RG-32 : le véhicule est vendu. Appelé par la conclusion d'une vente, qui a déjà contrôlé les droits. */
    public void markSold(UUID vehicleId) {
        vehicles.findById(vehicleId).orElseThrow().sell();
    }

    /** RG-05 : suppression logique. */
    public void delete(UUID ownerId, UUID id) {
        Vehicle vehicle = owned(ownerId, id, true);
        vehicle.delete(clock.instant());
        listings.vehicleDeleted(vehicle);
    }

    public View addPhoto(UUID ownerId, UUID id, byte[] content) {
        Vehicle vehicle = owned(ownerId, id, true);
        List<VehiclePhoto> current = currentPhotos(id);
        if (current.size() >= settings.getInt("files.vehicle.max_photos")) {
            throw limit("Nombre maximal de photos atteint.");
        }
        ImageSanitizer.Photo photo = images.process(
                content,
                new ImageSanitizer.Limits(
                        settings.getInt("files.photo.max_bytes"),
                        settings.getInt("files.photo.max_pixels"),
                        settings.getInt("files.vehicle.max_side")));
        FileType type = FileType.valueOf(photo.type().name());
        String publicId = storage.upload(Folders.vehicle(id), photo.content(), type, Visibility.PUBLIC);
        Uploads.afterRollback(() -> storage.delete(publicId, type, Visibility.PUBLIC));
        int position =
                current.stream().mapToInt(VehiclePhoto::getPosition).max().orElse(-1) + 1;
        photos.saveAndFlush(new VehiclePhoto(id, publicId, position));
        listings.photosChanged(vehicle);
        return views.of(vehicle);
    }

    public void removePhoto(UUID ownerId, UUID id, UUID photoId) {
        Vehicle vehicle = owned(ownerId, id, true);
        List<VehiclePhoto> current = currentPhotos(id);
        VehiclePhoto removed = current.stream()
                .filter(photo -> photo.getId().equals(photoId))
                .findFirst()
                .orElseThrow(VehicleViews::notFound);
        listings.checkPhotoRemoval(vehicle, current.size() - 1);
        removed.delete(clock.instant());
        photos.flush();
        listings.photosChanged(vehicle);
    }

    /** @param order toutes les photos, la principale d'abord */
    public View reorderPhotos(UUID ownerId, UUID id, List<UUID> order) {
        Vehicle vehicle = owned(ownerId, id, true);
        List<VehiclePhoto> current = currentPhotos(id);
        if (order.size() != current.size()
                || !current.stream().map(VehiclePhoto::getId).allMatch(order::contains)) {
            throw invalid("photoIds");
        }
        current.forEach(photo -> photo.moveTo(order.indexOf(photo.getId())));
        photos.flush();
        listings.photosChanged(vehicle);
        return views.of(vehicle);
    }

    /** Un document du même type remplace le précédent. */
    public View addDocument(UUID ownerId, UUID id, VehicleDocumentType type, LocalDate expiresAt, byte[] content) {
        Vehicle vehicle = owned(ownerId, id, true);
        if (type.expires() && expiresAt == null) {
            throw invalid("expiresAt");
        }
        if (documents.countByVehicleId(id) >= settings.getInt("files.vehicle.max_documents")) {
            throw limit("Trop de documents déposés. Contactez l'assistance.");
        }
        DocumentSanitizer.Checked checked = documentSanitizer.check(
                content,
                new ImageSanitizer.Limits(
                        settings.getInt("files.document.max_bytes"),
                        settings.getInt("files.photo.max_pixels"),
                        settings.getInt("files.document.max_side")));
        String publicId =
                storage.upload(Folders.vehicleDocuments(id), checked.content(), checked.type(), Visibility.PRIVATE);
        Uploads.afterRollback(() -> storage.delete(publicId, checked.type(), Visibility.PRIVATE));
        documents.findByVehicleIdAndDeletedAtIsNullOrderByCreatedAt(id).stream()
                .filter(document -> document.getType() == type)
                .forEach(document -> document.replace(clock.instant()));
        VehicleDocument filed = documents.saveAndFlush(
                new VehicleDocument(id, type, publicId, checked.type().getContentType(), expiresAt));
        if (type == VehicleDocumentType.ASSURANCE) {
            expiry.insuranceFiled(id, filed);
        }
        return views.of(vehicle);
    }

    public void removeDocument(UUID ownerId, UUID id, UUID documentId) {
        owned(ownerId, id, true);
        document(id, documentId).replace(clock.instant());
    }

    /** F-PRO-12 : chaque consultation est journalisée (SEC-06). */
    public DocumentFile ownDocument(UUID ownerId, UUID id, UUID documentId, String ip) {
        owned(ownerId, id, false);
        return read(id, documentId, ip);
    }

    DocumentFile read(UUID vehicleId, UUID documentId, String ip) {
        VehicleDocument document = documents
                .findById(documentId)
                .filter(found -> found.getVehicleId().equals(vehicleId))
                .orElseThrow(VehicleViews::notFound);
        FileType type = FileType.ofContentType(document.getContentType());
        byte[] content = storage.download(
                document.getPublicId(), type, Duration.ofSeconds(settings.getInt("files.document.link_seconds")));
        audit.record("DOCUMENT_VIEWED", "VEHICLE_DOCUMENT", documentId, null, null, ip);
        String name = document.getType().name().toLowerCase(Locale.ROOT) + "." + type.getExtension();
        return new DocumentFile(name, type.getContentType(), content);
    }

    VehicleDocument document(UUID vehicleId, UUID documentId) {
        return documents.findByVehicleIdAndDeletedAtIsNullOrderByCreatedAt(vehicleId).stream()
                .filter(document -> document.getId().equals(documentId))
                .findFirst()
                .orElseThrow(VehicleViews::notFound);
    }

    private List<VehiclePhoto> currentPhotos(UUID vehicleId) {
        return photos.findByVehicleIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(vehicleId);
    }

    private Vehicle owned(UUID ownerId, UUID id, boolean write) {
        Vehicle vehicle = views.find(id);
        parkings.require(ownerId, vehicle.getParkingId(), write);
        return vehicle;
    }

    /** Vérifie les références, puis préremplit catégorie et places d'après le modèle. */
    private Vehicle.Details completed(Vehicle.Details input, Vehicle existing) {
        requireKnown(ReferentialType.CATEGORIES, input.categoryId());
        input.equipmentIds().stream()
                .filter(id -> existing == null || !existing.getEquipmentIds().contains(id))
                .forEach(id -> requireKnown(ReferentialType.EQUIPMENTS, id));
        UUID categoryId = input.categoryId();
        Integer seats = input.seats();
        if (input.modelId() != null) {
            var model = referentials
                    .modelInfo(input.modelId())
                    // Un modèle retiré reste sur les véhicules qui le portent déjà.
                    .filter(info ->
                            info.active() || existing != null && input.modelId().equals(existing.getModelId()))
                    .orElseThrow(() -> invalid("modelId"));
            categoryId = categoryId != null ? categoryId : model.categoryId();
            seats = seats != null || model.seats() == null ? seats : Integer.valueOf(model.seats());
        }
        return new Vehicle.Details(
                input.modelId(),
                input.brandName(),
                input.modelName(),
                categoryId,
                input.trimLevel(),
                input.year(),
                input.plateNumber(),
                input.unregistered(),
                input.vin(),
                input.color(),
                input.fuel(),
                input.gearbox(),
                seats,
                input.doors(),
                input.mileage(),
                input.airConditioning(),
                input.equipmentIds());
    }

    private void requireKnown(ReferentialType type, UUID id) {
        if (id != null
                && referentials.list(type, null).stream()
                        .noneMatch(item -> item.getId().equals(id))) {
            throw invalid(type == ReferentialType.CATEGORIES ? "categoryId" : "equipmentIds");
        }
    }

    private void requireFree(Vehicle.Details details, UUID self) {
        requireFree(
                details.unregistered() ? null : Vehicle.normalize(details.plateNumber()),
                Vehicle.normalize(details.vin()),
                self);
    }

    /** RG-03. */
    private void requireFree(String plate, String vin, UUID self) {
        if (plate != null && vehicles.plateTaken(plate, self, VehicleStatus.VENDU)) {
            throw taken(PLATE_TAKEN, "Cette immatriculation est déjà enregistrée.");
        }
        if (vin != null && vehicles.vinTaken(vin, self, VehicleStatus.VENDU)) {
            throw taken(VIN_TAKEN, "Ce numéro de châssis est déjà enregistré.");
        }
    }

    private Vehicle save(Vehicle vehicle) {
        try {
            return vehicles.saveAndFlush(vehicle);
        } catch (DataIntegrityViolationException ex) {
            // Deux saisies simultanées : l'index de la base tranche.
            throw taken(PLATE_TAKEN, "Cette immatriculation est déjà enregistrée.");
        }
    }

    private static Vehicle apply(java.util.function.Supplier<Vehicle> change) {
        try {
            return change.get();
        } catch (IllegalArgumentException ex) {
            throw invalid(ex.getMessage());
        }
    }

    private static ApiException taken(String code, String detail) {
        return new ApiException(HttpStatus.CONFLICT, code, detail);
    }

    private static ApiException limit(String detail) {
        return new ApiException(HttpStatus.CONFLICT, LIMIT_REACHED, detail);
    }

    private static ApiException invalid(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Valeur invalide : " + field + ".");
    }
}
