package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.parking.domain.ParkingStatus;

/** Les établissements de l'espace : ceux que la personne possède et ceux qu'elle gère (F-PRO-03, F-PRO-04). */
@RestController
@RequestMapping("/api/v1/owner/workspace")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerWorkspace")
public class OwnerWorkspaceController {

    private final ParkingAccess access;

    /** Volontairement court : ni NINEA, ni RCCM, ni dossier, qui restent au propriétaire. */
    @Schema(name = "WorkspaceParking")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Adresse publique : /etablissement/{slug}")
            String slug,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ParkingStatus status,

            String statusReason,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Faux pour un gestionnaire")
            boolean owner) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listWorkspaceParkings")
    public List<Response> list() {
        return access.workspace(CurrentUser.id().orElseThrow()).stream()
                .map(item -> new Response(
                        item.id(), item.name(), item.slug(), item.status(), item.statusReason(), item.owner()))
                .toList();
    }
}
