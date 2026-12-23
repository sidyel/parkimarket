package sn.parkimarket.spot.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.spot.application.PublicSpotService;
import sn.parkimarket.spot.application.SpotCancellationTerms;
import sn.parkimarket.spot.domain.SpotSize;
import sn.parkimarket.spot.domain.SpotType;

/** F-CLI-40 : recherche de places, ouverte à tous. */
@RestController
@RequestMapping("/api/v1/public/spots")
@RequiredArgsConstructor
@Tag(name = "PublicSpots")
public class PublicSpotController {

    private final PublicSpotService spots;
    private final SpotCancellationTerms cancellationTerms;

    /** F-CLI-41 : la règle d'annulation d'une place au mois, montrée avant le paiement. */
    @Schema(name = "SpotCancellationTerms")
    public record TermsResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int windowHours,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int beforePercent,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int afterPercent) {}

    @GetMapping(value = "/cancellation-terms", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getSpotCancellationTerms", summary = "Règle d'annulation d'une place au mois")
    public TermsResponse terms() {
        var terms = cancellationTerms.current();
        return new TermsResponse(terms.windowHours(), terms.beforePercent(), terms.afterPercent());
    }

    @Schema(name = "PublicSpot")
    public record SpotResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String number,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String zoneName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotType type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotSize size,

            Long pricePerHour,
            Long pricePerDay,
            Long pricePerMonth,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID parkingId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String parkingName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String parkingSlug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String cityName) {}

    @GetMapping(value = "/search", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "searchSpots", summary = "Places libres sur la période, par ville, type et taille")
    public List<SpotResponse> search(
            @RequestParam(required = false) UUID cityId,
            @RequestParam(required = false) SpotType type,
            @RequestParam(required = false) SpotSize size,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return spots.search(cityId, type, size, from, to).stream()
                .map(found -> new SpotResponse(
                        found.spot().getId(),
                        found.spot().getNumber(),
                        found.zoneName(),
                        found.spot().getType(),
                        found.spot().getSize(),
                        found.spot().getPricePerHour(),
                        found.spot().getPricePerDay(),
                        found.spot().getPricePerMonth(),
                        found.parking().id(),
                        found.parking().name(),
                        found.parking().slug(),
                        found.parking().cityName()))
                .toList();
    }
}
