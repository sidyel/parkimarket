package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.ReservationExtensionService;

/**
 * F-CLI-27 : l'établissement répond aux demandes de prolongation. Volontairement sans {@code @RequiresFeature} : une
 * location en cours se termine même si un mode de paiement est désactivé entre-temps.
 */
@RestController
@RequestMapping("/api/v1/owner/reservations/{id}/extension")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerReservations")
public class OwnerReservationExtensionController {

    private final ReservationExtensionService extensions;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getReservationExtension", summary = "Dernière demande de prolongation (404 sinon)")
    public ExtensionResponse get(@PathVariable UUID id) {
        return extensions
                .latestForStaff(user(), id)
                .map(ExtensionResponse::of)
                .orElseThrow(() -> new sn.parkimarket.common.error.ApiException(
                        HttpStatus.NOT_FOUND, sn.parkimarket.common.error.ErrorCode.NOT_FOUND, "Aucune prolongation."));
    }

    @PostMapping(value = "/accept", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "acceptExtension")
    public ExtensionResponse accept(@PathVariable UUID id) {
        return ExtensionResponse.of(extensions.accept(user(), id));
    }

    @PostMapping(value = "/refuse", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "refuseExtension")
    public ExtensionResponse refuse(@PathVariable UUID id) {
        return ExtensionResponse.of(extensions.refuse(user(), id));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
