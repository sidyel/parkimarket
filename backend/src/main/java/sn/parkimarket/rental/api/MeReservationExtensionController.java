package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.ReservationExtensionService;

/** F-CLI-27 : le client demande à prolonger sa location en cours. Les heures sont celles de Dakar (RG-02). */
@RestController
@RequestMapping("/api/v1/me/reservations/{id}")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeReservations")
public class MeReservationExtensionController {

    private final ReservationExtensionService extensions;

    @Schema(name = "ExtendReservationRequest")
    public record ExtendRequest(
            @NotNull @Schema(description = "Nouvelle fin de la location, heure de Dakar")
            LocalDateTime end) {}

    @PostMapping(
            value = "/extend/quote",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "quoteExtension", summary = "Prix d'une prolongation, sans la demander")
    public ExtensionResponse.Quote quote(@PathVariable UUID id, @Valid @RequestBody ExtendRequest request) {
        return ExtensionResponse.Quote.of(extensions.quote(user(), id, request.end()));
    }

    @PostMapping(
            value = "/extend",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "extendReservation", summary = "Demander une prolongation")
    public ExtensionResponse extend(@PathVariable UUID id, @Valid @RequestBody ExtendRequest request) {
        return ExtensionResponse.of(extensions.request(user(), id, request.end()));
    }

    @GetMapping(value = "/extension", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "getMyExtension",
            summary = "La dernière demande de prolongation de cette réservation (404 s'il n'y en a pas)")
    public ExtensionResponse extension(@PathVariable UUID id) {
        return extensions
                .latestForClient(user(), id)
                .map(ExtensionResponse::of)
                .orElseThrow(() -> new sn.parkimarket.common.error.ApiException(
                        HttpStatus.NOT_FOUND, sn.parkimarket.common.error.ErrorCode.NOT_FOUND, "Aucune prolongation."));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
