package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.ListingViews;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingStatus;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.listing.domain.PricingUnit;
import sn.parkimarket.listing.domain.RentalTerms;
import sn.parkimarket.listing.domain.SaleTerms;
import sn.parkimarket.listing.domain.VehicleCondition;

/** Vue du propriétaire et de l'administrateur : version en ligne et modification en attente. */
@Schema(name = "Listing")
public record ListingResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID vehicleId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID parkingId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String parkingName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ListingType type,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ListingStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String title,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean titleCustom,
        String description,
        String statusReason,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean suspendedByAdmin,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pendingText,
        String pendingTitle,
        String pendingDescription,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean pendingPhotos,
        String changeReason,
        Rental rental,
        Sale sale,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Photos en ligne")
        List<ImageSet> photos,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Photos actuelles du véhicule")
        List<ImageSet> vehiclePhotos,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String vehicleName,
        String plateNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ListingViews.Missing> missing,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Visible du public")
        boolean visible,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String path,
        Instant submittedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long version) {

    @Schema(name = "Rental")
    public record Rental(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long pricePerDay,

            Long pricePerWeek,
            Long pricePerMonth,
            Long chauffeurPricePerDay,
            Long deposit,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int minDays,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int maxDays,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Option> options,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Périodes de tarif saisonnier (F-PRO-23)")
            List<Season> seasons) {}

    @Schema(name = "ListingSeason")
    public record Season(
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Date de Dakar, comprise")
            java.time.LocalDate startsOn,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Date de Dakar, comprise")
            java.time.LocalDate endsOn,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long pricePerDay) {}

    @Schema(name = "ListingOption")
    public record Option(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long price,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PricingUnit pricingUnit) {}

    @Schema(name = "Sale")
    public record Sale(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long price,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean negotiable,

            VehicleCondition condition,
            Integer warrantyMonths,
            String maintenanceHistory,
            Long depositAmount) {}

    static Rental rental(RentalTerms terms, Listing listing) {
        return terms == null
                ? null
                : new Rental(
                        terms.getPricePerDay(),
                        terms.getPricePerWeek(),
                        terms.getPricePerMonth(),
                        terms.getChauffeurPricePerDay(),
                        terms.getDeposit(),
                        terms.getMinDays(),
                        terms.getMaxDays(),
                        listing.getOptions().stream()
                                .map(option -> new Option(option.name(), option.price(), option.pricingUnit()))
                                .toList(),
                        listing.getSeasons().stream()
                                .map(season -> new Season(
                                        season.name(), season.startsOn(), season.endsOn(), season.pricePerDay()))
                                .toList());
    }

    static Sale sale(SaleTerms terms) {
        return terms == null
                ? null
                : new Sale(
                        terms.getPrice(),
                        terms.isNegotiable(),
                        terms.getCondition(),
                        terms.getWarrantyMonths(),
                        terms.getMaintenanceHistory(),
                        terms.getDepositAmount());
    }

    static ListingResponse of(ListingViews.View view, ImageUrls images) {
        Listing listing = view.listing();
        return new ListingResponse(
                listing.getId(),
                listing.getVehicleId(),
                listing.getParkingId(),
                view.parking().name(),
                listing.getType(),
                listing.getStatus(),
                listing.getTitle(),
                listing.isTitleCustom(),
                listing.getDescription(),
                listing.getStatusReason(),
                listing.isSuspendedByAdmin(),
                listing.isPendingText(),
                listing.getPendingTitle(),
                listing.getPendingDescription(),
                listing.isPendingPhotos(),
                listing.getChangeReason(),
                rental(view.rental(), listing),
                sale(view.sale()),
                view.livePhotos().stream()
                        .map(photo -> images.publicImage(photo.getPublicId()))
                        .toList(),
                view.vehicle().photos().stream()
                        .map(photo -> images.publicImage(photo.getPublicId()))
                        .toList(),
                view.vehicle().brandName() + " " + view.vehicle().modelName(),
                view.vehicle().vehicle().getPlateNumber(),
                view.missing(),
                view.visible(),
                view.path(),
                listing.getSubmittedAt(),
                listing.getVersion());
    }
}
