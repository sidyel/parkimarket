package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.AlertLinks;
import sn.parkimarket.admin.domain.AdminAlert;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.web.PageResponse;

/** F-ADM-02 : alertes « À traiter », et celles déjà traitées, de la plus récente à la plus ancienne. */
@RestController
@RequestMapping("/api/v1/admin/alerts")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminAlerts")
public class AdminAlertController {

    private final AdminAlertService alerts;
    private final List<AlertLinks> links;

    @Schema(name = "AdminAlertLink")
    public record LinkResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "RESERVATION, PAYMENT, PARKING ou OWNER")
            String kind,

            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Page de l'administration")
            String path) {}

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
            Instant createdAt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<LinkResponse> links,

            @Schema(description = "Vide tant que l'alerte est ouverte")
            Instant resolvedAt,

            @Schema(description = "Note de l'administrateur ; vide si le système a levé l'alerte")
            String note,

            String decision) {}

    @Schema(name = "HandleAlertRequest")
    public record HandleRequest(
            @NotBlank @Size(max = 1000) String note,

            @Schema(description = "CASH_PAYMENT_DISPUTED : DEBLOQUER_COMMISSION ou ANNULER_COMMISSION ; vide sinon")
            String decision,

            @Schema(description = "PURCHASE_* : montant à rembourser au client (vide = tout ce qui est bloqué)")
            @jakarta.validation.constraints.Positive
            Long amount) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listAdminAlerts", summary = "Alertes ouvertes, ou traitées avec resolved=true")
    public PageResponse<Response> list(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "false") boolean resolved) {
        int number = Math.max(page, 1);
        int length = Math.min(Math.max(size, 1), 100);
        return PageResponse.from(resolved ? alerts.handled(number, length) : alerts.open(number, length), this::of);
    }

    @PostMapping(
            value = "/{id}/handle",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "handleAdminAlert", summary = "Marquer une alerte comme traitée, avec une note")
    public Response handle(@PathVariable UUID id, @Valid @RequestBody HandleRequest request, HttpServletRequest http) {
        return of(alerts.handle(
                id,
                CurrentUser.id().orElseThrow(),
                request.note(),
                request.decision(),
                request.amount(),
                http.getRemoteAddr()));
    }

    private Response of(AdminAlert alert) {
        return new Response(
                alert.getId(),
                alert.getType(),
                alert.getEntityType(),
                alert.getEntityId(),
                alert.getParkingId(),
                alert.getDetail(),
                alert.getCreatedAt(),
                links.stream()
                        .flatMap(provider -> provider.of(alert).stream())
                        .map(link -> new LinkResponse(link.kind(), link.reference(), link.path()))
                        .toList(),
                alert.getResolvedAt(),
                alert.getResolutionNote(),
                alert.getResolutionDecision());
    }
}
