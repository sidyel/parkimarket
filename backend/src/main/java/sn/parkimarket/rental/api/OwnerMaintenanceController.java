package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.MaintenanceService;
import sn.parkimarket.rental.domain.MaintenancePeriod;

/** F-PRO-15 : périodes d'indisponibilité d'un véhicule. Les heures sont celles de Dakar (RG-02). */
@RestController
@RequestMapping("/api/v1/owner/vehicles/{vehicleId}/maintenance")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerMaintenance")
public class OwnerMaintenanceController {

    private final MaintenanceService maintenance;

    @Schema(name = "MaintenanceRequest")
    public record Request(
            @NotNull @Schema(description = "Heure de Dakar, sans fuseau")
            LocalDateTime start,

            @NotNull @Schema(description = "Heure de Dakar, sans fuseau")
            LocalDateTime end,

            @Size(max = 200) String reason) {}

    @Schema(name = "MaintenancePeriod")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant start,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant end,

            String reason) {

        static Response of(MaintenancePeriod period) {
            return new Response(period.getId(), period.getStartAt(), period.getEndAt(), period.getReason());
        }
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMaintenance")
    public List<Response> list(@PathVariable UUID vehicleId) {
        return maintenance.list(user(), vehicleId).stream().map(Response::of).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createMaintenance")
    public Response create(@PathVariable UUID vehicleId, @Valid @RequestBody Request request) {
        return Response.of(maintenance.create(user(), vehicleId, request.start(), request.end(), request.reason()));
    }

    @PutMapping(
            value = "/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateMaintenance")
    public Response update(@PathVariable UUID vehicleId, @PathVariable UUID id, @Valid @RequestBody Request request) {
        return Response.of(maintenance.update(user(), vehicleId, id, request.start(), request.end(), request.reason()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteMaintenance")
    public void delete(@PathVariable UUID vehicleId, @PathVariable UUID id) {
        maintenance.delete(user(), vehicleId, id);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
