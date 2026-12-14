package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.auth.application.EmailChangeService;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.user.api.MeResponse;
import sn.parkimarket.user.api.MeViews;

/** F-CLI-04 : changement d'adresse e-mail, confirmé par un code envoyé à la nouvelle adresse. */
@RestController
@RequestMapping("/api/v1/me/email")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "Email")
public class EmailChangeController {

    private final MeViews views;
    private final EmailChangeService changes;

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(operationId = "requestEmailChange", summary = "Envoie un code à la nouvelle adresse (SEC-04)")
    public EmailChangeResponse requestEmailChange(
            @Valid @RequestBody EmailChangeRequest request, @Parameter(hidden = true) HttpServletRequest http) {
        return new EmailChangeResponse(changes.request(
                CurrentUser.id().orElseThrow(), request.email(), request.currentPassword(), http.getRemoteAddr()));
    }

    @PostMapping(path = "/confirm", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "confirmEmailChange", summary = "Applique la nouvelle adresse (SEC-05)")
    public MeResponse confirmEmailChange(@Valid @RequestBody EmailConfirmationRequest request) {
        return views.of(changes.confirm(CurrentUser.id().orElseThrow(), request.code()));
    }
}
