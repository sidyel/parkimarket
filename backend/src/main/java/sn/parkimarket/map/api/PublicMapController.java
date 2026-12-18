package sn.parkimarket.map.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.map.application.MapConfigService;
import sn.parkimarket.parking.application.PublicParkingService;

/** F-CLI-13 : la carte des établissements. Sans clé de carte, `enabled` est faux et rien d'autre n'est renseigné. */
@RestController
@RequestMapping("/api/v1/public/map")
@RequiredArgsConstructor
@Tag(name = "PublicMap")
public class PublicMapController {

    private final MapConfigService config;
    private final PublicParkingService parkings;

    @Schema(name = "MapPoint")
    public record Point(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String slug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            double latitude,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            double longitude,

            String address) {}

    @Schema(name = "MapData")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean enabled,

            String tileUrl,
            String attribution,
            Double centerLat,
            Double centerLng,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Point> points) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMap")
    public ResponseEntity<Response> get() {
        var current = config.current();
        Response body = current.isEmpty()
                ? new Response(false, null, null, null, null, List.of())
                : new Response(
                        true,
                        current.get().tileUrl(),
                        current.get().attribution(),
                        current.get().centerLat(),
                        current.get().centerLng(),
                        parkings.onMap().stream()
                                .map(point -> new Point(
                                        point.slug(),
                                        point.name(),
                                        point.latitude(),
                                        point.longitude(),
                                        point.address()))
                                .toList());
        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(60, TimeUnit.SECONDS).cachePublic())
                .body(body);
    }
}
