package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.parking.application.ManagerService;

/** F-PRO-04 : les invitations à gérer un établissement, acceptées ou refusées par la personne invitée. */
@RestController
@RequestMapping("/api/v1/me/manager-invitations")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeManagerInvitations")
public class MeManagerInvitationController {

    private final ManagerService managers;

    @Schema(name = "ManagerInvitationToAnswer")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String establishment) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyManagerInvitations")
    public List<Response> list() {
        return managers.invitationsFor(user()).stream()
                .map(pending -> new Response(pending.id(), pending.establishment()))
                .toList();
    }

    @PostMapping("/{id}/accept")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "acceptManagerInvitation")
    public void accept(@PathVariable UUID id, @Parameter(hidden = true) HttpServletRequest http) {
        managers.accept(user(), id, http.getRemoteAddr());
    }

    @PostMapping("/{id}/refuse")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "refuseManagerInvitation")
    public void refuse(@PathVariable UUID id, @Parameter(hidden = true) HttpServletRequest http) {
        managers.refuse(user(), id, http.getRemoteAddr());
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
