package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.listing.application.RentalPolicyService;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.parking.api.PublicParkingResponse;
import sn.parkimarket.vehicle.domain.Fuel;
import sn.parkimarket.vehicle.domain.Gearbox;

/** Ni plaque, ni châssis, ni téléphone : rien qui permette de contourner la plateforme. */
@Schema(name = "PublicListing")
public record PublicListingResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ListingType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        String description,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String path,
        ListingResponse.Rental rental,
        ListingResponse.Sale sale,
        @Schema(description = "Conditions de location") RentalPolicyService.Terms conditions,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ImageSet> photos,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Car vehicle,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PublicParkingResponse parking,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "AVAILABLE, REMOVED (plus disponible) ou SOLD (vendu)")
        String availability,

        Instant publishedAt) {

    @Schema(name = "PublicVehicle")
    public record Car(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String brandName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String modelName,

            String categoryName,
            String categorySlug,
            String trimLevel,
            Integer year,
            String color,
            Fuel fuel,
            Gearbox gearbox,
            Integer seats,
            Integer doors,
            Integer mileage,
            Boolean airConditioning,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<String> equipments,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Documents vérifiés (F-PRO-12)")
            boolean documentsVerified) {}

    static PublicListingResponse of(PublicListingService.Fiche fiche, ImageUrls images) {
        var view = fiche.view();
        Listing listing = view.listing();
        var car = view.vehicle().vehicle();
        return new PublicListingResponse(
                listing.getId(),
                listing.getType(),
                listing.getTitle(),
                listing.getDescription(),
                view.path(),
                ListingResponse.rental(view.rental(), listing),
                ListingResponse.sale(view.sale()),
                fiche.conditions(),
                view.livePhotos().stream()
                        .map(photo -> images.publicImage(photo.getPublicId()))
                        .toList(),
                new Car(
                        view.vehicle().brandName(),
                        view.vehicle().modelName(),
                        fiche.categoryName(),
                        fiche.categorySlug(),
                        car.getTrimLevel(),
                        number(car.getYear()),
                        car.getColor(),
                        car.getFuel(),
                        car.getGearbox(),
                        number(car.getSeats()),
                        number(car.getDoors()),
                        number(car.getMileage()),
                        car.getAirConditioning(),
                        fiche.equipments(),
                        view.vehicle().verified()),
                PublicParkingResponse.of(fiche.parking(), images),
                fiche.availability().name(),
                listing.getPublishedAt());
    }

    private static Integer number(Number value) {
        return value == null ? null : value.intValue();
    }
}
