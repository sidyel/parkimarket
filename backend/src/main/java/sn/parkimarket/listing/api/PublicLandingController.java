package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.listing.application.LandingService;

/** SEO-20 : pages ville × catégorie. */
@RestController
@RequestMapping("/api/v1/public/landings")
@RequiredArgsConstructor
@Tag(name = "PublicLandings")
public class PublicLandingController {

    private final LandingService landings;

    @Schema(name = "Landing")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String cityName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String citySlug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String categoryName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String categorySlug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long listings,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long establishments,

            Long minPrice,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Au moins le seuil d'annonces actives")
            boolean indexable,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String intro,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String path) {}

    @GetMapping(value = "/{type}/{city}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getLanding", summary = "SEO-20 : inventaire et texte d'une page ville × catégorie")
    public Response get(
            @PathVariable String type,
            @PathVariable String city,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String category) {
        var landing = landings.of(type, city, category)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.NOT_FOUND, sn.parkimarket.common.error.ErrorCode.NOT_FOUND, "Introuvable."));
        return new Response(
                landing.type(),
                landing.cityName(),
                landing.citySlug(),
                landing.categoryName(),
                landing.categorySlug(),
                landing.listings(),
                landing.establishments(),
                landing.minPrice(),
                landing.indexable(),
                landing.intro(),
                landing.path());
    }
}
