package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.AuditQueryService;
import sn.parkimarket.admin.infrastructure.AuditLogQueryRepository.Criteria;

/** F-ADM-53 : consultation du journal d'audit, réservée à l'administrateur. */
@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminAudit")
public class AdminAuditController {

    private final AuditQueryService audit;

    @Schema(name = "AuditLogItem")
    public record Item(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt,

            UUID actorId,
            String actorName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String action,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String entityType,

            UUID entityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String ip) {}

    @Schema(name = "AuditLogPage")
    public record Page(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Item> items,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long total,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int page,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int pageSize) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "listAuditLogs",
            summary = "Journal d'audit, du plus récent au plus ancien ; filtres : qui, quoi, période")
    public Page list(
            @RequestParam(required = false) UUID actorId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "" + AuditQueryService.DEFAULT_SIZE) int size) {
        AuditQueryService.Page found = audit.search(new Criteria(actorId, action, entityType, from, to), page, size);
        return new Page(
                found.items().stream()
                        .map(item -> new Item(
                                item.id(),
                                item.createdAt(),
                                item.actorId(),
                                item.actorName(),
                                item.action(),
                                item.entityType(),
                                item.entityId(),
                                item.before(),
                                item.after(),
                                item.ip()))
                        .toList(),
                found.total(),
                found.page(),
                found.pageSize());
    }
}
