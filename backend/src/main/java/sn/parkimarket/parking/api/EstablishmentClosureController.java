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
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.parking.application.EstablishmentClosureService;

/** F-CLI-06 : fermer son établissement (propriétaire seulement). */
@RestController
@RequestMapping("/api/v1/owner/parkings/{pid}")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
@Tag(name = "OwnerParkings")
public class EstablishmentClosureController {

    private final EstablishmentClosureService closure;

    @Schema(name = "EstablishmentClosureCheck")
    public record Check(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean closable,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description =
                            "OPEN_RENTAL, OPEN_PURCHASE, OPEN_SPOT, OPEN_SPOT_SUBSCRIPTION, OPEN_DISPUTE, MONEY_OWED_TO_YOU, MONEY_OWED_BY_YOU")
            List<String> reasons) {}

    @Schema(name = "EstablishmentClosureRequest")
    public record Request(@NotBlank @Size(max = 200) String confirmName) {}

    @GetMapping(value = "/closure-check", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "checkEstablishmentClosure", summary = "Ce qui empêche de fermer l'établissement")
    public Check check(@PathVariable UUID pid) {
        List<String> reasons = closure.reasons(CurrentUser.id().orElseThrow(), pid);
        return new Check(reasons.isEmpty(), reasons);
    }

    @PostMapping("/close")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "closeEstablishment", summary = "Ferme l'établissement (F-CLI-06)")
    public void close(
            @PathVariable UUID pid,
            @Valid @RequestBody Request request,
            @Parameter(hidden = true) HttpServletRequest http) {
        closure.close(CurrentUser.id().orElseThrow(), pid, request.confirmName(), http.getRemoteAddr());
    }
}
