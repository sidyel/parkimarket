package sn.parkimarket.vehicle.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehicleDocument;
import sn.parkimarket.vehicle.domain.VehiclePhoto;
import sn.parkimarket.vehicle.infrastructure.VehicleDocumentRepository;
import sn.parkimarket.vehicle.infrastructure.VehiclePhotoRepository;
import sn.parkimarket.vehicle.infrastructure.VehicleRepository;

/** Lecture d'un véhicule avec ses photos, ses documents et son badge. */
@Component
@RequiredArgsConstructor
public class VehicleViews {

    private final VehicleRepository vehicles;
    private final VehiclePhotoRepository photos;
    private final VehicleDocumentRepository documents;
    private final ReferentialService referentials;
    private final SettingService settings;
    private final Clock clock;

    /** @param verified les trois documents sont validés et non expirés */
    public record View(
            Vehicle vehicle,
            String brandName,
            String modelName,
            List<VehiclePhoto> photos,
            List<VehicleDocument> documents,
            boolean verified,
            int minPhotos) {}

    public View of(Vehicle vehicle) {
        String brand = vehicle.getBrandName();
        String model = vehicle.getModelName();
        if (vehicle.getModelId() != null) {
            var info = referentials.modelInfo(vehicle.getModelId()).orElseThrow();
            brand = info.brandName();
            model = info.name();
        }
        List<VehicleDocument> current = documents.findByVehicleIdAndDeletedAtIsNullOrderByCreatedAt(vehicle.getId());
        LocalDate today = LocalDate.ofInstant(clock.instant(), ZoneId.of("Africa/Dakar"));
        return new View(
                vehicle,
                brand,
                model,
                photos.findByVehicleIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(vehicle.getId()),
                current,
                VehicleDocument.allVerified(current, today),
                settings.getInt("files.vehicle.min_photos"));
    }

    /** Pour les annonces : le véhicule quel que soit son propriétaire, déjà contrôlé par l'appelant. */
    public View byId(UUID id) {
        return of(find(id));
    }

    /** Photos désignées, même retirées depuis : la version en ligne d'une annonce peut les montrer encore. */
    public List<VehiclePhoto> photosByIds(List<UUID> ids) {
        var found = photos.findAllById(ids);
        return ids.stream()
                .flatMap(id -> found.stream().filter(photo -> photo.getId().equals(id)))
                .toList();
    }

    Vehicle find(UUID id) {
        return vehicles.findByIdAndDeletedAtIsNull(id).orElseThrow(VehicleViews::notFound);
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }
}
