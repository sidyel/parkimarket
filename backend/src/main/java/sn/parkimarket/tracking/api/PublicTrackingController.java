package sn.parkimarket.tracking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.tracking.application.TrackingConfigService;

/** MKT-01, MKT-10 : les identifiants de mesure que le navigateur peut charger, après accord du visiteur. */
@RestController
@RequestMapping("/api/v1/public/tracking")
@RequiredArgsConstructor
@Tag(name = "PublicTracking")
public class PublicTrackingController {

    private final TrackingConfigService config;

    @Schema(name = "TrackingGoogle")
    public record GoogleResponse(String gtmId, String ga4Id) {}

    @Schema(name = "TrackingMeta")
    public record MetaResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String pixelId) {}

    @Schema(name = "TrackingConfig")
    public record Response(
            @Schema(description = "Absent tant que `tracking.google` est coupé ou sans identifiant")
            GoogleResponse google,

            @Schema(description = "Absent tant que `tracking.meta` est coupé ou sans identifiant")
            MetaResponse meta) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getTrackingConfig")
    public ResponseEntity<Response> get() {
        var current = config.current();
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS).cachePublic())
                .body(new Response(
                        current.google() == null
                                ? null
                                : new GoogleResponse(
                                        current.google().gtmId(),
                                        current.google().ga4Id()),
                        current.meta() == null
                                ? null
                                : new MetaResponse(current.meta().pixelId())));
    }
}
