package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.parking.application.ManagerService;
import sn.parkimarket.parking.domain.ParkingManager;

/** F-PRO-04 : les gestionnaires d'un établissement, réservés à son propriétaire (matrice 2.1). */
@RestController
@RequestMapping("/api/v1/owner/parkings/{pid}/managers")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
@Tag(name = "OwnerManagers")
public class OwnerManagerController {

    private final ManagerService managers;

    @Schema(name = "ManagerInvitation")
    public record Invitation(
            @NotBlank @Size(max = 24) String phone,

            @Size(max = 50) @Schema(description = "Autres établissements du propriétaire à partager en même temps")
            List<UUID> otherParkingIds) {}

    @Schema(name = "ParkingManager")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String phone,

            @Schema(description = "Prénom et nom, une fois le compte rattaché")
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ParkingManager.State status) {

        static Response of(ManagerService.View view) {
            return new Response(view.id(), view.phone(), view.name(), view.status());
        }
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listParkingManagers")
    public List<Response> list(@PathVariable UUID pid) {
        return managers.list(user(), pid).stream().map(Response::of).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "inviteParkingManager")
    public List<Response> invite(
            @PathVariable UUID pid,
            @Valid @RequestBody Invitation request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return managers.invite(user(), pid, request.phone(), request.otherParkingIds(), http.getRemoteAddr()).stream()
                .map(Response::of)
                .toList();
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "removeParkingManager")
    public void remove(
            @PathVariable UUID pid,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean everywhere,
            @Parameter(hidden = true) HttpServletRequest http) {
        managers.deactivate(user(), pid, id, everywhere, http.getRemoteAddr());
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
