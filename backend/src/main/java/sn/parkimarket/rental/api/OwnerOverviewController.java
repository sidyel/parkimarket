package sn.parkimarket.rental.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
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
import sn.parkimarket.rental.application.OwnerOverviewService;
import sn.parkimarket.rental.domain.ReservationStatus;

/** F-PRO-60 tableau de bord et F-PRO-30 planning du parc, pour le propriétaire et ses gestionnaires. */
@RestController
@RequestMapping("/api/v1/owner/parkings/{parkingId}")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerOverview")
public class OwnerOverviewController {

    private final OwnerOverviewService overview;

    @Schema(name = "OwnerMovement")
    public record Movement(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            ReservationStatus status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant at,

            String clientName,
            String vehicle) {

        static Movement of(OwnerOverviewService.Movement movement) {
            return new Movement(
                    movement.reservation().getId(),
                    movement.reservation().getReference(),
                    movement.reservation().getStatus(),
                    movement.at(),
                    movement.clientName(),
                    movement.vehicle());
        }
    }

    @Schema(name = "OwnerDashboard")
    public record Dashboard(
            @JsonInclude(JsonInclude.Include.NON_NULL)
            @Schema(description = "Encaissé ce mois-ci, hors frais de service. Absent pour un gestionnaire")
            Long revenue,

            @JsonInclude(JsonInclude.Include.NON_NULL)
            @Schema(description = "FCFA : encaissé ce mois moins la commission ; absent pour un gestionnaire")
            Long revenueAfterCommission,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int occupancyPercent,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int vehicles,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int availableVehicles,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Movement> departures,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Movement> returns,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Nombre d'avis visibles (RG-41)")
            long reviewCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Note moyenne des avis visibles")
            double reviewAverage,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Les derniers avis reçus (RG-41)")
            List<sn.parkimarket.review.api.ReviewResponse> recentReviews) {}

    @Schema(name = "PlanningVehicle")
    public record Vehicle(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String label,

            String plate) {}

    @Schema(name = "PlanningEvent", description = "Une réservation, ou une maintenance si reservationId est absent")
    public record Event(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID vehicleId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant start,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant end,

            UUID reservationId,
            String reference,
            ReservationStatus status,
            String clientName,

            @Schema(description = "Motif de la maintenance") String reason) {

        static Event of(OwnerOverviewService.Event event) {
            var reservation = event.reservation();
            return new Event(
                    event.vehicleId(),
                    event.start(),
                    event.end(),
                    reservation == null ? null : reservation.getId(),
                    reservation == null ? null : reservation.getReference(),
                    reservation == null ? null : reservation.getStatus(),
                    event.clientName(),
                    event.reason());
        }
    }

    @Schema(name = "Planning")
    public record Planning(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            LocalDate from,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int days,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Vehicle> vehicles,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Event> events) {}

    @GetMapping(value = "/dashboard", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getParkingDashboard", summary = "Tableau de bord de l'établissement")
    public Dashboard dashboard(@PathVariable UUID parkingId) {
        var found = overview.dashboard(user(), parkingId);
        return new Dashboard(
                found.revenue(),
                found.revenueAfterCommission(),
                found.occupancyPercent(),
                found.vehicles(),
                found.availableVehicles(),
                found.departures().stream().map(Movement::of).toList(),
                found.returns().stream().map(Movement::of).toList(),
                found.reviews().count(),
                found.reviews().average(),
                found.recentReviews().stream()
                        .map(sn.parkimarket.review.api.ReviewResponse::of)
                        .toList());
    }

    @GetMapping(value = "/planning", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getParkingPlanning", summary = "Réservations et maintenances du parc, sur quelques jours")
    public Planning planning(
            @PathVariable UUID parkingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(defaultValue = "7") int days) {
        var found = overview.planning(user(), parkingId, from, days);
        return new Planning(
                found.from(),
                found.days(),
                found.vehicles().stream()
                        .map(vehicle -> new Vehicle(vehicle.id(), vehicle.label(), vehicle.plate()))
                        .toList(),
                found.events().stream().map(Event::of).toList());
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
