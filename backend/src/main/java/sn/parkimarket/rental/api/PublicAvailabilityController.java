package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.rental.application.AvailabilityService;

/** F-CLI-20 : périodes indisponibles d'une annonce, sans aucun détail sur ce qui les occupe. */
@RestController
@RequestMapping("/api/v1/public/listings/{id}/availability")
@RequiredArgsConstructor
@Tag(name = "PublicAvailability")
public class PublicAvailabilityController {

    private final AvailabilityService availability;

    @Schema(name = "BlockedPeriod")
    public record Blocked(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant start,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant end) {}

    @Schema(name = "Availability")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Blocked> unavailable) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "getAvailability",
            summary = "Périodes indisponibles dans la fenêtre demandée (heures de Dakar)")
    public Response get(
            @PathVariable UUID id,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime to) {
        return new Response(availability.blocked(id, from, to).stream()
                .map(slot -> new Blocked(slot.startsAt(), slot.endsAt()))
                .toList());
    }
}
