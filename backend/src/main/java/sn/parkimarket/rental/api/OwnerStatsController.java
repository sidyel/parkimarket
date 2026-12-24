package sn.parkimarket.rental.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.OwnerStatsService;

/** F-PRO-65 : statistiques de l'établissement, pour le propriétaire et ses gestionnaires (sans revenus pour eux). */
@RestController
@RequestMapping("/api/v1/owner/parkings/{parkingId}/stats")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerStats")
public class OwnerStatsController {

    private final OwnerStatsService stats;

    @Schema(name = "StatsVehicle")
    public record VehicleLine(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID vehicleId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String label,

            String plate,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int rentals,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int cancellations,

            @JsonInclude(JsonInclude.Include.NON_NULL)
            @Schema(description = "FCFA encaissés pour ce véhicule ; absent pour un gestionnaire")
            Long revenue) {}

    @Schema(name = "StatsListing")
    public record ListingLine(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID listingId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long views) {}

    @Schema(name = "StatsDay")
    public record DayLine(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            LocalDate day,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long views) {}

    @Schema(name = "OwnerStats")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            LocalDate from,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            LocalDate to,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Locations commencées sur la période")
            int rentals,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int cancellations,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Annulées sur annulées + louées")
            int cancellationPercent,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long reviewCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            double averageRating,

            @JsonInclude(JsonInclude.Include.NON_NULL)
            @Schema(
                    description =
                            "Encaissé sur la période (définition du tableau de bord) ; absent pour un gestionnaire")
            Long revenue,

            @JsonInclude(JsonInclude.Include.NON_NULL) Long revenueAfterCommission,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<VehicleLine> vehicles,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long totalViews,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<ListingLine> listings,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<DayLine> viewsPerDay) {

        static Response of(OwnerStatsService.Stats s) {
            return new Response(
                    s.from(),
                    s.to(),
                    s.rentals(),
                    s.cancellations(),
                    s.cancellationPercent(),
                    s.reviews().count(),
                    s.reviews().average(),
                    s.revenue(),
                    s.revenueAfterCommission(),
                    s.vehicles().stream()
                            .map(v -> new VehicleLine(
                                    v.vehicleId(), v.label(), v.plate(), v.rentals(), v.cancellations(), v.revenue()))
                            .toList(),
                    s.totalViews(),
                    s.listings().stream()
                            .map(l -> new ListingLine(l.listingId(), l.title(), l.type(), l.views()))
                            .toList(),
                    s.viewsPerDay().stream()
                            .map(d -> new DayLine(d.day(), d.views()))
                            .toList());
        }
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getOwnerStats", summary = "Statistiques de la période (par défaut le mois en cours)")
    public Response get(
            @PathVariable UUID parkingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return Response.of(stats.stats(CurrentUser.id().orElseThrow(), parkingId, from, to));
    }
}
