package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** Chacun ne lit que son propre compte : l'identifiant vient du jeton, jamais de la requête (SEC-03). */
@RestController
@RequestMapping("/api/v1/me")
@RequiredArgsConstructor
@Tag(name = "Me")
public class MeController {

    private final UserService users;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(operationId = "getMe")
    public MeResponse getMe() {
        return CurrentUser.id()
                .flatMap(users::findById)
                .filter(User::canSignIn)
                .map(MeResponse::of)
                .orElseThrow(
                        () -> new ApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "Reconnectez-vous."));
    }
}
