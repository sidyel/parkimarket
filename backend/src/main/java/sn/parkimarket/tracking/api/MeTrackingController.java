package sn.parkimarket.tracking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.tracking.application.MarketingEventService;

/** MKT-10 : le navigateur confirme un événement déjà envoyé au Pixel, avec le même {@code event_id}. */
@RestController
@RequestMapping("/api/v1/me/tracking")
@RequiredArgsConstructor
@Tag(name = "MeTracking")
public class MeTrackingController {

    private final MarketingEventService events;

    @Schema(name = "MarketingEventRequest")
    public record Input(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            MarketingEventService.Kind kind,

            @NotBlank @Size(max = 80) @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String eventId,

            @Schema(description = "Vrai seulement si le visiteur a accepté la publicité ; sinon rien n'est gardé")
            boolean adsConsent) {}

    @PostMapping(value = "/events", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "recordMarketingEvent")
    public void record(@Valid @RequestBody Input input) {
        events.record(CurrentUser.id().orElseThrow(), input.kind(), input.eventId(), input.adsConsent());
    }
}
