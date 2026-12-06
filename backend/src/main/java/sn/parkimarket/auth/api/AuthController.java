package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.auth.application.LoginService;
import sn.parkimarket.auth.application.PasswordChangeService;
import sn.parkimarket.auth.application.SessionService;
import sn.parkimarket.common.security.CurrentUser;

/** F-CLI-02 : connexion, renouvellement, déconnexion et changement de mot de passe. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Auth")
public class AuthController {

    private final LoginService logins;
    private final SessionService sessions;
    private final PasswordChangeService passwordChanges;
    private final RefreshCookie cookie;

    @PostMapping(path = "/auth/login", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "login", summary = "Connexion (F-CLI-02, SEC-04)")
    public ResponseEntity<SessionResponse> login(
            @Valid @RequestBody LoginRequest request, @Parameter(hidden = true) HttpServletRequest http) {
        return cookie.respond(logins.login(request.identifier(), request.password(), http.getRemoteAddr()));
    }

    @PostMapping(path = "/auth/refresh", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "refresh", summary = "Nouveaux jetons depuis le cookie (SEC-02)")
    public ResponseEntity<SessionResponse> refresh(
            @Parameter(hidden = true) @CookieValue(name = RefreshCookie.NAME, defaultValue = "") String token) {
        return cookie.respond(sessions.renew(token));
    }

    @PostMapping("/auth/logout")
    @Operation(operationId = "logout", summary = "Déconnexion (SEC-02)")
    public ResponseEntity<Void> logout(
            @Parameter(hidden = true) @CookieValue(name = RefreshCookie.NAME, defaultValue = "") String token) {
        sessions.close(token);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie.expired())
                .build();
    }

    @PostMapping(path = "/me/password", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(operationId = "changePassword", summary = "Nouveau mot de passe ; les autres connexions tombent")
    public ResponseEntity<SessionResponse> changePassword(
            @Valid @RequestBody ChangePasswordRequest request, @Parameter(hidden = true) HttpServletRequest http) {
        return cookie.respond(passwordChanges.change(
                CurrentUser.id().orElseThrow(),
                request.currentPassword(),
                request.newPassword(),
                http.getRemoteAddr()));
    }
}
