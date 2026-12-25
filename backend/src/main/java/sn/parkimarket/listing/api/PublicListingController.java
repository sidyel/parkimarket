package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.listing.application.SearchCriteria;
import sn.parkimarket.listing.application.SearchService;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.vehicle.domain.Fuel;
import sn.parkimarket.vehicle.domain.Gearbox;

/** F-CLI-11, F-CLI-12, F-CLI-14 : ce qu'un visiteur voit des annonces. */
@RestController
@RequestMapping("/api/v1/public/listings")
@RequiredArgsConstructor
@Tag(name = "PublicListings")
public class PublicListingController {

    private final PublicListingService listings;
    private final SearchService search;
    private final sn.parkimarket.listing.application.ListingViewCounter viewCounter;
    private final ImageUrls images;
    private final sn.parkimarket.listing.application.ShareImageService shareImages;

    private static final int MAX_PAGE = 10_000;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "searchListings")
    public SearchResponse search(
            @RequestParam(defaultValue = "LOCATION") ListingType type,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) UUID brand,
            @RequestParam(required = false) UUID model,
            @RequestParam(required = false) List<String> category,
            @RequestParam(required = false) Integer yearMin,
            @RequestParam(required = false) Integer yearMax,
            @RequestParam(required = false) Long priceMin,
            @RequestParam(required = false) Long priceMax,
            @RequestParam(required = false) Fuel fuel,
            @RequestParam(required = false) Gearbox gearbox,
            @RequestParam(required = false) Integer seats,
            @RequestParam(defaultValue = "false") boolean chauffeur,
            @RequestParam(defaultValue = "false") boolean airConditioning,
            @RequestParam(required = false) @Size(max = 80) String q,
            @RequestParam(defaultValue = "RECENT") SearchCriteria.Sort sort,
            @RequestParam(defaultValue = "1") @Min(1) @Max(MAX_PAGE) int page,
            @RequestParam(required = false) String parking,
            @RequestParam(required = false) @Min(-90) @Max(90) Double lat,
            @RequestParam(required = false) @Min(-180) @Max(180) Double lng) {
        return SearchResponse.of(
                search.search(new SearchCriteria(
                        type,
                        city,
                        district,
                        brand,
                        model,
                        category,
                        yearMin,
                        yearMax,
                        priceMin,
                        priceMax,
                        fuel == null ? null : fuel.name(),
                        gearbox == null ? null : gearbox.name(),
                        seats,
                        chauffeur,
                        airConditioning,
                        q,
                        sort,
                        page,
                        parking,
                        lat,
                        lng)),
                images);
    }

    @io.swagger.v3.oas.annotations.media.Schema(name = "CompareLimit")
    public record CompareLimit(
            @io.swagger.v3.oas.annotations.media.Schema(
                    requiredMode = io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED)
            int max) {}

    /** F-CLI-18 : le nombre maximal de véhicules comparables (réglage), pour que l'écran n'en propose pas plus. */
    @GetMapping(value = "/compare/limit", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getCompareLimit")
    public CompareLimit compareLimit() {
        return new CompareLimit(listings.compareLimit());
    }

    /** F-CLI-18 : comparer des véhicules côte à côte (`ids` répété, 3 au plus, même offre). */
    @GetMapping(value = "/compare", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "comparePublicListings")
    public List<PublicListingResponse> compare(@RequestParam(name = "ids") List<UUID> ids) {
        return listings.compare(ids).stream()
                .map(fiche -> PublicListingResponse.of(fiche, images))
                .toList();
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getPublicListing")
    public PublicListingResponse get(@PathVariable UUID id) {
        return PublicListingResponse.of(listings.byId(id), images);
    }

    /**
     * F-PRO-65 : le navigateur signale qu'une personne a ouvert la fiche (jamais le rendu côté serveur, qui
     * compterait aussi les robots). Rien n'est conservé de la personne ; robots et équipe de l'établissement sont
     * écartés. Toujours 204 : le visiteur n'a pas à savoir si sa vue a compté.
     */
    @PostMapping("/{id}/view")
    @Operation(operationId = "recordListingView")
    public org.springframework.http.ResponseEntity<Void> view(
            @PathVariable UUID id,
            @org.springframework.web.bind.annotation.RequestHeader(
                            value = org.springframework.http.HttpHeaders.USER_AGENT,
                            required = false)
                    String userAgent) {
        viewCounter.record(
                id, userAgent, sn.parkimarket.common.security.CurrentUser.id().orElse(null));
        return org.springframework.http.ResponseEntity.noContent().build();
    }

    /** SEO-04, MKT-13 : image de partage 1 200 × 630 (photo, titre, prix, nom de la plateforme). */
    @GetMapping(value = "/{id}/share-image", produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(operationId = "getListingShareImage")
    public org.springframework.http.ResponseEntity<byte[]> shareImage(@PathVariable UUID id) {
        return org.springframework.http.ResponseEntity.ok()
                .cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofHours(6))
                        .cachePublic())
                .body(shareImages.of(id));
    }

    @GetMapping(value = "/code/{code}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getPublicListingByCode")
    public PublicListingResponse byCode(@PathVariable String code) {
        return PublicListingResponse.of(listings.byCode(code), images);
    }
}
