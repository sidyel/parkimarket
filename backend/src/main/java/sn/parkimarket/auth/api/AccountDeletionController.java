package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.auth.application.AccountDeletionService;
import sn.parkimarket.common.security.CurrentUser;

/** F-CLI-06 : supprimer son compte. */
@RestController
@RequestMapping("/api/v1/me/account")
@RequiredArgsConstructor
@Tag(name = "Account")
public class AccountDeletionController {

    private final AccountDeletionService deletion;

    @Schema(name = "AccountDeletionCheck")
    public record Check(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean deletable,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description =
                            "OPEN_RENTAL, OPEN_PURCHASE, OPEN_SPOT, OPEN_SPOT_SUBSCRIPTION, OPEN_DISPUTE, MONEY_OWED_TO_YOU, MONEY_OWED_BY_YOU, ESTABLISHMENT_OPEN, LAST_SUPER_ADMIN")
            List<String> reasons) {}

    @Schema(name = "AccountDeletionRequest")
    public record Request(@NotBlank @Size(max = 200) String password) {

        /** Évite qu'un mot de passe se retrouve dans un journal (SEC-10). */
        @Override
        public String toString() {
            return "AccountDeletionRequest[…]";
        }
    }

    @GetMapping(value = "/deletion-check", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "checkAccountDeletion", summary = "Ce qui empêche de supprimer le compte (F-CLI-06)")
    public Check check() {
        List<String> reasons = deletion.reasons(CurrentUser.id().orElseThrow());
        return new Check(reasons.isEmpty(), reasons);
    }

    @PostMapping(value = "/delete")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteAccount", summary = "Supprime le compte (F-CLI-06)")
    public void delete(@Valid @RequestBody Request request, @Parameter(hidden = true) HttpServletRequest http) {
        deletion.delete(CurrentUser.id().orElseThrow(), request.password(), http.getRemoteAddr());
    }
}
