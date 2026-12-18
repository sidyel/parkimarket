package sn.parkimarket.report.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.report.application.ReportService;
import sn.parkimarket.report.domain.ReportReason;
import sn.parkimarket.report.domain.ReportTarget;

/** F-CLI-53 : signaler une annonce, un établissement, un avis, un message ou une personne. */
@RestController
@RequestMapping("/api/v1/me/reports")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeReports")
public class MeReportController {

    private final ReportService reports;

    @Schema(name = "ReportRequest")
    public record Input(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ReportTarget targetType,

            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID targetId,

            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ReportReason reason,

            @Size(max = 500) String details) {}

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createReport")
    public ReportResponse create(@Valid @RequestBody Input input) {
        return ReportResponse.of(
                reports.create(
                        CurrentUser.id().orElseThrow(),
                        input.targetType(),
                        input.targetId(),
                        input.reason(),
                        input.details()),
                null);
    }
}
