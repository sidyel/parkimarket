package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.SettingAdminService;
import sn.parkimarket.admin.domain.SettingType;

/** F-ADM-50 : paramètres généraux, réservés à l'administrateur. */
@RestController
@RequestMapping("/api/v1/admin/settings")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminSettings")
public class AdminSettingController {

    private final SettingAdminService settings;

    @Schema(name = "Setting")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String key,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String value,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SettingType type,

            String description) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listSettings", summary = "Paramètres généraux (hors modules et référencement)")
    public List<Response> list() {
        return settings.list().stream().map(AdminSettingController::of).toList();
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "updateSettings",
            summary = "Change plusieurs paramètres d'un coup (clé → valeur) ; tout ou rien, journalisé")
    public List<Response> update(
            @RequestBody Map<String, String> values, @Parameter(hidden = true) HttpServletRequest http) {
        return settings.update(values, http.getRemoteAddr()).stream()
                .map(AdminSettingController::of)
                .toList();
    }

    private static Response of(SettingAdminService.Entry entry) {
        return new Response(entry.key(), entry.value(), entry.type(), entry.description());
    }
}
