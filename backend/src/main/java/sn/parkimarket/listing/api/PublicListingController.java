package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.PublicListingService;

/** F-CLI-14 : ce qu'un visiteur voit d'une annonce. */
@RestController
@RequestMapping("/api/v1/public/listings")
@RequiredArgsConstructor
@Tag(name = "PublicListings")
public class PublicListingController {

    private final PublicListingService listings;
    private final ImageUrls images;

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getPublicListing")
    public PublicListingResponse get(@PathVariable UUID id) {
        return PublicListingResponse.of(listings.visible(id), images);
    }
}
