package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.ListingViews;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingType;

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
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<ImageSet> photos) {

    static PublicListingResponse of(ListingViews.View view, ImageUrls images) {
        Listing listing = view.listing();
        return new PublicListingResponse(
                listing.getId(),
                listing.getType(),
                listing.getTitle(),
                listing.getDescription(),
                view.path(),
                ListingResponse.rental(view.rental(), listing),
                ListingResponse.sale(view.sale()),
                view.livePhotos().stream()
                        .map(photo -> images.publicImage(photo.getPublicId()))
                        .toList());
    }
}
