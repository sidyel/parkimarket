package sn.parkimarket.report.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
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
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.report.application.ReportService;

/** F-ADM-22 : traiter un signalement, une décision et une note. */
@RestController
@RequestMapping("/api/v1/admin/reports")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminReports")
public class AdminReportController {

    private static final int LIMIT = 100;

    private final ReportService reports;

    @Schema(name = "ReportHandleRequest")
    public record Handle(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "CLASSER, AVERTIR ou SUSPENDRE")
            String decision,

            @Size(max = 500) String note,

            @Schema(description = "AVERTIR : le texte envoyé à la personne visée") @Size(max = 500)
            String warning) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listAdminReports")
    public List<ReportResponse> list(@RequestParam(defaultValue = "true") boolean open) {
        return reports.list(open, LIMIT).stream()
                .map(report ->
                        ReportResponse.of(report, reports.subjectOf(report).orElse(null)))
                .toList();
    }

    @PostMapping(
            value = "/{id}/handle",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "handleReport")
    public ReportResponse handle(
            @PathVariable UUID id, @Valid @RequestBody Handle body, @Parameter(hidden = true) HttpServletRequest http) {
        return ReportResponse.of(
                reports.handle(
                        CurrentUser.id().orElseThrow(),
                        id,
                        body.decision(),
                        body.note(),
                        body.warning(),
                        http.getRemoteAddr()),
                null);
    }
}
