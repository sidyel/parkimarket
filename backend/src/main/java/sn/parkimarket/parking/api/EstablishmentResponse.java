package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.parking.application.EstablishmentService.Dossier;
import sn.parkimarket.parking.domain.DocumentStatus;
import sn.parkimarket.parking.domain.DocumentType;
import sn.parkimarket.parking.domain.EstablishmentType;
import sn.parkimarket.parking.domain.OpeningHours;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingStatus;
import sn.parkimarket.parking.domain.ServiceType;

/** Dossier vu par son propriétaire. Les documents n'ont pas d'adresse : ils passent par l'API. */
@Schema(name = "Establishment")
public record EstablishmentResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) EstablishmentType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ParkingStatus status,

        @Schema(description = "Motif du refus ou de la suspension")
        String statusReason,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean verified,
        String description,
        String ninea,
        String rccm,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String phone,
        String address,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID cityId,
        UUID districtId,
        BigDecimal latitude,
        BigDecimal longitude,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Document> documents,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Photo> photos,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<DocumentType> missingDocuments,
        ImageSet logo,
        ImageSet banner,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean acceptsDirectPayment,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<OpeningDay> openingHours,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ServiceType> services) {

    @Schema(name = "EstablishmentDocument")
    public record Document(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            DocumentType type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String contentType,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            DocumentStatus status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant uploadedAt) {}

    @Schema(name = "EstablishmentPhoto")
    public record Photo(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ImageSet image) {}

    static EstablishmentResponse of(Dossier dossier, ImageUrls images) {
        Parking parking = dossier.parking();
        return new EstablishmentResponse(
                parking.getId(),
                parking.getType(),
                parking.getName(),
                parking.getSlug(),
                parking.getStatus(),
                parking.getStatusReason(),
                parking.isVerified(),
                parking.getDescription(),
                parking.getNinea(),
                parking.getRccm(),
                parking.getPhone(),
                parking.getAddress(),
                parking.getCityId(),
                parking.getDistrictId(),
                parking.getLatitude(),
                parking.getLongitude(),
                parking.getCreatedAt(),
                dossier.documents().stream()
                        .map(document -> new Document(
                                document.getId(),
                                document.getType(),
                                document.getContentType(),
                                document.getStatus(),
                                document.getCreatedAt()))
                        .toList(),
                dossier.photos().stream()
                        .map(photo -> new Photo(photo.getId(), images.publicImage(photo.getPublicId())))
                        .toList(),
                dossier.missing(),
                parking.getLogoPublicId() == null ? null : images.publicImage(parking.getLogoPublicId()),
                parking.getBannerPublicId() == null ? null : images.publicImage(parking.getBannerPublicId()),
                parking.isAcceptsCash(),
                parking.getOpeningHours().stream()
                        .sorted(Comparator.comparingInt(OpeningHours::getDayOfWeek))
                        .map(day -> new OpeningDay(
                                day.getDayOfWeek(),
                                day.getOpensAt(),
                                day.getClosesAt(),
                                day.isClosed(),
                                day.isAllDay()))
                        .toList(),
                parking.getServices().stream().sorted().toList());
    }
}
