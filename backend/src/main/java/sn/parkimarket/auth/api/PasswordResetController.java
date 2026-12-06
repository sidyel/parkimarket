package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.auth.application.PasswordResetService;

/** F-CLI-03 : mot de passe oublié. Routes ouvertes aux visiteurs. */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
@Tag(name = "PasswordReset")
public class PasswordResetController {

    private final PasswordResetService resets;

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(operationId = "forgotPassword", summary = "Demande un code ; même réponse dans tous les cas")
    public void forgotPassword(
            @Valid @RequestBody ForgotPasswordRequest request, @Parameter(hidden = true) HttpServletRequest http) {
        resets.request(request.identifier(), http.getRemoteAddr());
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "resetPassword", summary = "Nouveau mot de passe avec le code (F-CLI-03, SEC-02)")
    public void resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        resets.reset(request.identifier(), request.code(), request.newPassword());
    }
}
