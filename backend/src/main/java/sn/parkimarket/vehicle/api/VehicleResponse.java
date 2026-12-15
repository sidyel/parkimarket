package sn.parkimarket.vehicle.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.vehicle.application.VehicleViews.View;
import sn.parkimarket.vehicle.domain.Fuel;
import sn.parkimarket.vehicle.domain.Gearbox;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehicleDocumentStatus;
import sn.parkimarket.vehicle.domain.VehicleDocumentType;
import sn.parkimarket.vehicle.domain.VehicleStatus;

@Schema(name = "Vehicle")
public record VehicleResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID parkingId,
        UUID modelId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String brandName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String modelName,
        UUID categoryId,
        String trimLevel,
        Integer year,
        String plateNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean unregistered,
        String vin,
        String color,
        Fuel fuel,
        Gearbox gearbox,
        Integer seats,
        Integer doors,
        Integer mileage,
        Boolean airConditioning,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) VehicleStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<UUID> equipmentIds,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Photo> photos,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Document> documents,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Badge « documents vérifiés »")
        boolean documentsVerified,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Photos nécessaires pour publier")
        int minPhotos,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    @Schema(name = "VehiclePhoto")
    public record Photo(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ImageSet image) {}

    /** Sans adresse : le fichier passe par l'API. */
    @Schema(name = "VehicleDocument")
    public record Document(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            VehicleDocumentType type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            VehicleDocumentStatus status,

            LocalDate expiresAt,
            String rejectionReason) {}

    static VehicleResponse of(View view, ImageUrls images) {
        Vehicle vehicle = view.vehicle();
        return new VehicleResponse(
                vehicle.getId(),
                vehicle.getParkingId(),
                vehicle.getModelId(),
                view.brandName(),
                view.modelName(),
                vehicle.getCategoryId(),
                vehicle.getTrimLevel(),
                number(vehicle.getYear()),
                vehicle.getPlateNumber(),
                vehicle.isUnregistered(),
                vehicle.getVin(),
                vehicle.getColor(),
                vehicle.getFuel(),
                vehicle.getGearbox(),
                number(vehicle.getSeats()),
                number(vehicle.getDoors()),
                vehicle.getMileage(),
                vehicle.getAirConditioning(),
                vehicle.getStatus(),
                vehicle.getEquipmentIds().stream().sorted().toList(),
                view.photos().stream()
                        .map(photo -> new Photo(photo.getId(), images.publicImage(photo.getPublicId())))
                        .toList(),
                view.documents().stream()
                        .map(document -> new Document(
                                document.getId(),
                                document.getType(),
                                document.getStatus(),
                                document.getExpiresAt(),
                                document.getRejectionReason()))
                        .toList(),
                view.verified(),
                view.minPhotos(),
                vehicle.getCreatedAt());
    }

    private static Integer number(Short value) {
        return value == null ? null : value.intValue();
    }
}
