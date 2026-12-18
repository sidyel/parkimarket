package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.parking.application.PublicParkingService;
import sn.parkimarket.parking.domain.EstablishmentType;
import sn.parkimarket.parking.domain.ServiceType;

@Schema(name = "PublicParking")
public record PublicParkingResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) java.util.UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String slug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String name,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) EstablishmentType type,
        String description,
        String address,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String cityName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String citySlug,
        String districtName,
        String districtSlug,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean verified,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean acceptsCash,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int memberSince,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<OpeningDay> openingHours,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ServiceType> services,
        ImageSet logo,
        ImageSet banner,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ImageSet> photos) {

    public static PublicParkingResponse of(PublicParkingService.Page page, ImageUrls images) {
        var parking = page.parking();
        return new PublicParkingResponse(
                parking.getId(),
                parking.getSlug(),
                parking.getName(),
                parking.getType(),
                parking.getDescription(),
                parking.getAddress(),
                page.cityName(),
                page.citySlug(),
                page.districtName(),
                page.districtSlug(),
                parking.isVerified(),
                parking.isAcceptsCash(),
                // Fuseau de Dakar : UTC toute l'année.
                parking.getCreatedAt()
                        .atZone(java.time.ZoneId.of("Africa/Dakar"))
                        .getYear(),
                page.openingHours().stream()
                        .map(day -> new OpeningDay(
                                day.getDayOfWeek(),
                                day.getOpensAt(),
                                day.getClosesAt(),
                                day.isClosed(),
                                day.isAllDay()))
                        .toList(),
                page.services(),
                images.publicImage(parking.getLogoPublicId()),
                images.publicImage(parking.getBannerPublicId()),
                page.photoIds().stream().map(images::publicImage).toList());
    }
}
