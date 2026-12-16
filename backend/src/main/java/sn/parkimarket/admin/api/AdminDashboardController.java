package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.YearMonth;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.DashboardService;

/** F-ADM-01 : indicateurs clés, réservés à l'administrateur. */
@RestController
@RequestMapping("/api/v1/admin/dashboard")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminDashboard")
public class AdminDashboardController {

    private final DashboardService dashboard;

    @Schema(name = "AdminIndicators")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, example = "2026-12")
            String month,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Encaissé en ligne, net des remboursements")
            long onlineVolume,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Encaissé en paiement direct")
            long cashVolume,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long commissionsEarned,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long cashCommissionsUnsettled,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long activeParkings,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long publishedListings,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long reservations,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long newClients) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getAdminIndicators", summary = "Indicateurs d'un mois ; sans mois, le mois en cours")
    public Response get(@RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth month) {
        var found = dashboard.of(month);
        return new Response(
                found.month().toString(),
                found.onlineVolume(),
                found.cashVolume(),
                found.commissionsEarned(),
                found.cashCommissionsUnsettled(),
                found.activeParkings(),
                found.publishedListings(),
                found.reservations(),
                found.newClients());
    }
}
