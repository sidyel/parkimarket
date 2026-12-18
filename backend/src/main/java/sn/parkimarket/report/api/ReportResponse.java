package sn.parkimarket.report.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.report.domain.Report;
import sn.parkimarket.report.domain.ReportReason;
import sn.parkimarket.report.domain.ReportTarget;

@Schema(name = "Report")
public record ReportResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReportTarget targetType,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID targetId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReportReason reason,

        String details,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "OUVERT ou TRAITE")
        String status,

        String handledNote,

        String decision,

        @Schema(description = "La personne visée (propriétaire, auteur…), pour suspendre son compte")
        UUID subjectUserId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    static ReportResponse of(Report report, UUID subjectUserId) {
        return new ReportResponse(
                report.getId(),
                report.getTargetType(),
                report.getTargetId(),
                report.getReason(),
                report.getDetails(),
                report.getStatus(),
                report.getHandledNote(),
                report.getDecision(),
                subjectUserId,
                report.getCreatedAt());
    }
}
