package sn.parkimarket.spot.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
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
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.spot.application.SpotService;
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.ParkingZone;
import sn.parkimarket.spot.domain.SpotSize;
import sn.parkimarket.spot.domain.SpotStatus;
import sn.parkimarket.spot.domain.SpotType;

/** F-PRO-50 à 52 : zones, places, tarifs et plan d'occupation. */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerSpots")
public class OwnerSpotController {

    private final SpotService spots;

    @Schema(name = "SpotZone")
    public record ZoneResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name) {

        static ZoneResponse of(ParkingZone zone) {
            return new ZoneResponse(zone.getId(), zone.getName());
        }
    }

    public record ZoneInput(@NotBlank @Size(max = 80) String name) {}

    /** Obligatoires : numéro, type, taille et un tarif (F-PRO-50, F-PRO-51) ; la zone est « Principale » par défaut. */
    @Schema(name = "SpotInput")
    public record SpotInput(
            @NotBlank @Size(max = 20) String number,
            @NotNull SpotType type,
            @NotNull SpotSize size,
            @Positive Long pricePerHour,
            @Positive Long pricePerDay,
            @Positive Long pricePerMonth,
            UUID zoneId) {

        ParkingSpot.Details details() {
            if (pricePerHour == null && pricePerDay == null && pricePerMonth == null) {
                throw new ApiException(
                        org.springframework.http.HttpStatus.BAD_REQUEST,
                        "PRICE_REQUIRED",
                        "Indiquez au moins un tarif : à l'heure, au jour ou au mois.");
            }
            return new ParkingSpot.Details(number, type, size, pricePerHour, pricePerDay, pricePerMonth);
        }
    }

    public record StatusInput(@NotNull SpotStatus status) {}

    @Schema(name = "OwnerSpot")
    public record SpotResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID zoneId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String number,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotType type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotSize size,

            Long pricePerHour,
            Long pricePerDay,
            Long pricePerMonth,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotStatus status) {

        static SpotResponse of(ParkingSpot spot) {
            return new SpotResponse(
                    spot.getId(),
                    spot.getZoneId(),
                    spot.getNumber(),
                    spot.getType(),
                    spot.getSize(),
                    spot.getPricePerHour(),
                    spot.getPricePerDay(),
                    spot.getPricePerMonth(),
                    spot.getStatus());
        }
    }

    @Schema(name = "OccupancyCell")
    public record CellResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String number,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String zoneName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotType type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotSize size,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotService.State state) {}

    // ----- zones -----

    @GetMapping(value = "/parkings/{pid}/zones", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listSpotZones")
    public List<ZoneResponse> zones(@PathVariable UUID pid) {
        return spots.zones(user(), pid).stream().map(ZoneResponse::of).toList();
    }

    @PostMapping(value = "/parkings/{pid}/zones", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createSpotZone")
    public ZoneResponse createZone(@PathVariable UUID pid, @Valid @RequestBody ZoneInput input) {
        return ZoneResponse.of(spots.createZone(user(), pid, input.name()));
    }

    @PutMapping(value = "/zones/{zid}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "renameSpotZone")
    public ZoneResponse renameZone(@PathVariable UUID zid, @Valid @RequestBody ZoneInput input) {
        return ZoneResponse.of(spots.renameZone(user(), zid, input.name()));
    }

    @DeleteMapping("/zones/{zid}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteSpotZone")
    public void deleteZone(@PathVariable UUID zid) {
        spots.deleteZone(user(), zid);
    }

    // ----- places -----

    @GetMapping(value = "/parkings/{pid}/spots", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listSpots")
    public List<SpotResponse> list(@PathVariable UUID pid) {
        return spots.spots(user(), pid).stream().map(SpotResponse::of).toList();
    }

    @PostMapping(value = "/parkings/{pid}/spots", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createSpot")
    public SpotResponse create(@PathVariable UUID pid, @Valid @RequestBody SpotInput input) {
        return SpotResponse.of(spots.createSpot(user(), pid, input.zoneId(), input.details()));
    }

    /** Variante de l'API de référence (11) : la zone est dans l'adresse. */
    @PostMapping(value = "/zones/{zid}/spots", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createSpotInZone")
    public SpotResponse createInZone(@PathVariable UUID zid, @Valid @RequestBody SpotInput input) {
        UUID parking = spots.zoneParking(user(), zid);
        return SpotResponse.of(spots.createSpot(user(), parking, zid, input.details()));
    }

    @PutMapping(value = "/spots/{sid}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateSpot")
    public SpotResponse update(@PathVariable UUID sid, @Valid @RequestBody SpotInput input) {
        return SpotResponse.of(spots.updateSpot(user(), sid, input.zoneId(), input.details()));
    }

    @PutMapping(value = "/spots/{sid}/status", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "changeSpotStatus")
    public SpotResponse status(@PathVariable UUID sid, @Valid @RequestBody StatusInput input) {
        return SpotResponse.of(spots.changeStatus(user(), sid, input.status()));
    }

    @DeleteMapping("/spots/{sid}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteSpot")
    public void delete(@PathVariable UUID sid) {
        spots.deleteSpot(user(), sid);
    }

    // ----- occupation -----

    @GetMapping(value = "/parkings/{pid}/occupancy", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getSpotOccupancy", summary = "Plan d'occupation, à rafraîchir toutes les 30 secondes")
    public List<CellResponse> occupancy(@PathVariable UUID pid) {
        return spots.occupancy(user(), pid).stream()
                .map(cell -> new CellResponse(
                        cell.spot().getId(),
                        cell.spot().getNumber(),
                        cell.zoneName(),
                        cell.spot().getType(),
                        cell.spot().getSize(),
                        cell.state()))
                .toList();
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
