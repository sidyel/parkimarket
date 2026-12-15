package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.common.web.PageResponse;

/** F-ADM-02 : alertes ouvertes, de la plus récente à la plus ancienne. */
@RestController
@RequestMapping("/api/v1/admin/alerts")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminAlerts")
public class AdminAlertController {

    private final AdminAlertService alerts;

    @Schema(name = "AdminAlert")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String entityType,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID entityId,

            UUID parkingId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String detail,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listAdminAlerts", summary = "Alertes ouvertes (À traiter)")
    public PageResponse<Response> list(
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                alerts.open(Math.max(page, 1), Math.min(Math.max(size, 1), 100)),
                alert -> new Response(
                        alert.getId(),
                        alert.getType(),
                        alert.getEntityType(),
                        alert.getEntityId(),
                        alert.getParkingId(),
                        alert.getDetail(),
                        alert.getCreatedAt()));
    }
}
