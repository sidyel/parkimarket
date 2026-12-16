package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.rental.application.ClientIdentityService;
import sn.parkimarket.user.api.IdentityResponse;

/** Identité et photo du client d'une réservation, pour l'établissement concerné seulement (F-CLI-05, SEC-03). */
@RestController
@RequestMapping("/api/v1/owner/reservations/{reservationId}/client")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerClientIdentity")
public class OwnerClientIdentityController {

    private final ClientIdentityService clients;
    private final ImageUrls images;

    @Schema(name = "ReservationClient")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            IdentityResponse identity,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Vérifiée par l'administrateur, ou à votre guichet : valable chez vous seulement")
            boolean verifiedHere,

            @Schema(description = "Photo de profil, adresse signée à durée limitée")
            ImageSet photo) {

        static Response of(ClientIdentityService.ClientView view, ImageUrls images) {
            return new Response(
                    IdentityResponse.of(view.identity()),
                    view.verifiedHere(),
                    view.avatarId() == null ? null : images.privateImage(view.avatarId()));
        }
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getReservationClient")
    public Response get(@PathVariable UUID reservationId) {
        return Response.of(clients.view(user(), reservationId), images);
    }

    @Schema(name = "CounterCheck")
    public record CounterCheck(
            @jakarta.validation.constraints.NotNull
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "CNI ou PASSEPORT")
            sn.parkimarket.user.domain.IdentityDocumentType identityType,

            @jakarta.validation.constraints.NotNull
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Fin de validité du permis (RG-14)")
            java.time.LocalDate licenseExpiresOn) {}

    @PostMapping(
            value = "/verify",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "verifyClientAtCounter",
            summary = "Identité vérifiée au guichet, sur présentation des originaux, pour cet établissement")
    public Response verify(
            @PathVariable UUID reservationId,
            @jakarta.validation.Valid @org.springframework.web.bind.annotation.RequestBody CounterCheck request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return Response.of(
                clients.verifyAtCounter(
                        user(),
                        reservationId,
                        request.identityType(),
                        request.licenseExpiresOn(),
                        http.getRemoteAddr()),
                images);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
