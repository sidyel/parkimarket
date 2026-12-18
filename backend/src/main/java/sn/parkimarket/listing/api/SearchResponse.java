package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.SearchService;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.vehicle.domain.Fuel;
import sn.parkimarket.vehicle.domain.Gearbox;

@Schema(name = "SearchResult")
public record SearchResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Card> items,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long total,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int page,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int pageSize) {

    /** Ce qu'une carte affiche ; aucune donnée privée. */
    @Schema(name = "ListingCard")
    public record Card(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ListingType type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String path,

            ImageSet photo,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Par jour, ou prix de vente")
            long price,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean withChauffeur,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String cityName,

            String districtName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String parkingName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String parkingSlug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean verified,

            Integer seats,
            Fuel fuel,
            Gearbox gearbox,
            Boolean airConditioning,

            @Schema(description = "Kilomètres depuis la position du visiteur ; seulement avec sort=DISTANCE")
            Double distanceKm) {}

    static SearchResponse of(SearchService.Result result, ImageUrls images) {
        return new SearchResponse(
                result.hits().stream().map(hit -> card(hit, images)).toList(),
                result.total(),
                result.page(),
                result.pageSize());
    }

    static Card card(SearchService.Hit hit, ImageUrls images) {
        var row = hit.row();
        return new Card(
                row.id(),
                ListingType.valueOf(row.type()),
                row.title(),
                hit.path(),
                images.publicImage(hit.photoPublicId()),
                row.price(),
                row.withChauffeur(),
                row.cityName(),
                row.districtName(),
                row.parkingName(),
                row.parkingSlug(),
                row.verified(),
                row.seats(),
                row.fuel() == null ? null : Fuel.valueOf(row.fuel()),
                row.gearbox() == null ? null : Gearbox.valueOf(row.gearbox()),
                row.airConditioning(),
                row.distanceKm() == null ? null : Math.round(row.distanceKm() * 10) / 10.0);
    }
}
