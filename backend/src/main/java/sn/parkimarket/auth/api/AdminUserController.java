package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.auth.application.UserAdminService;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.common.web.PageResponse;
import sn.parkimarket.user.domain.UserStatus;

/** F-ADM-10 : gestion des utilisateurs par l'administrateur. */
@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminUsers")
public class AdminUserController {

    private final UserAdminService accounts;
    private final ImageUrls images;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "searchUsers", summary = "Comptes, 20 par page, les plus récents d'abord")
    public PageResponse<AdminUserSummary> search(
            @Parameter(description = "Nom, e-mail ou numéro") @RequestParam(required = false) String q,
            @RequestParam(required = false) UserStatus status,
            @RequestParam(defaultValue = "0") int page) {
        return PageResponse.from(accounts.search(q, status, page), AdminUserSummary::of);
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getUser", summary = "Fiche complète et historique")
    public AdminUserDetail get(@PathVariable UUID id) {
        var detail = accounts.detail(id);
        return AdminUserDetail.of(detail, images.privateImage(detail.user().getAvatarPublicId()));
    }

    @PostMapping("/{id}/suspend")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "suspendUser", summary = "Coupe l'accès immédiatement")
    public void suspend(
            @PathVariable UUID id,
            @Valid @RequestBody SuspensionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        accounts.suspend(actor(), id, request.reason(), http.getRemoteAddr());
    }

    @PostMapping("/{id}/reactivate")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "reactivateUser")
    public void reactivate(@PathVariable UUID id, @Parameter(hidden = true) HttpServletRequest http) {
        accounts.reactivate(actor(), id, http.getRemoteAddr());
    }

    @PostMapping("/{id}/password-reset")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(operationId = "sendPasswordReset", summary = "Envoie au titulaire un code de réinitialisation")
    public void sendPasswordReset(@PathVariable UUID id, @Parameter(hidden = true) HttpServletRequest http) {
        accounts.sendPasswordReset(actor(), id, http.getRemoteAddr());
    }

    private static UUID actor() {
        return CurrentUser.id().orElseThrow();
    }
}
