package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.HomeService;

/** F-CLI-10. */
@RestController
@RequestMapping("/api/v1/public/home")
@RequiredArgsConstructor
@Tag(name = "PublicHome")
public class HomeController {

    private final HomeService home;
    private final ImageUrls images;

    @Schema(name = "HomeParking")
    public record PopularParking(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String slug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String cityName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long listings,

            ImageSet logo) {}

    @Schema(name = "HomeCity")
    public record City(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String slug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long rentals,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long sales) {}

    @Schema(name = "Home")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<SearchResponse.Card> featured,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<PopularParking> parkings,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<City> cities) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getHome")
    public Response get() {
        var page = home.home();
        return new Response(
                page.featured().stream()
                        .map(hit -> SearchResponse.card(hit, images))
                        .toList(),
                page.parkings().stream()
                        .map(popular -> new PopularParking(
                                popular.counts().slug(),
                                popular.counts().name(),
                                popular.counts().cityName(),
                                popular.counts().listings(),
                                images.publicImage(popular.logoPublicId())))
                        .toList(),
                page.cities().stream()
                        .map(city -> new City(city.slug(), city.name(), city.rentals(), city.sales()))
                        .toList());
    }
}
