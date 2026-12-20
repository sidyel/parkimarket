package sn.parkimarket.spot.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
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
import sn.parkimarket.spot.application.SpotAccessService;
import sn.parkimarket.spot.application.SpotBookingViews;

/** F-PRO-36, F-PRO-53 : scan du QR code d'une place, entrées et sorties. */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerSpotAccess")
public class OwnerSpotAccessController {

    private final SpotAccessService access;
    private final SpotBookingViews views;

    @Schema(name = "SpotScanRequest")
    public record ScanRequest(@NotBlank @Size(max = 200) String code) {}

    @Schema(name = "SpotScanResult")
    public record ScanResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            SpotBookingResponse booking,

            @Schema(description = "ENTRY, EXIT ou NONE", requiredMode = Schema.RequiredMode.REQUIRED)
            String action) {}

    @PostMapping(
            value = "/parkings/{pid}/spot-bookings/scan",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "scanSpotQr",
            summary = "Un code inconnu ou d'un autre établissement donne « introuvable »")
    public ScanResponse scan(@PathVariable UUID pid, @Valid @RequestBody ScanRequest request) {
        return response(access.scan(user(), pid, request.code()));
    }

    @GetMapping(value = "/parkings/{pid}/spot-bookings/by-plate", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "findSpotBookingsByPlate")
    public List<ScanResponse> byPlate(@PathVariable UUID pid, @RequestParam(defaultValue = "") String plate) {
        return access.byPlate(user(), pid, plate).stream().map(this::response).toList();
    }

    @PostMapping(value = "/spot-bookings/{id}/entry", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "enterSpot")
    public SpotBookingResponse entry(@PathVariable UUID id) {
        return SpotBookingResponse.of(views.of(access.enter(user(), id)));
    }

    @PostMapping(value = "/spot-bookings/{id}/exit", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "exitSpot", summary = "Le dépassement éventuel est facturé et encaissé sur place")
    public SpotBookingResponse exit(@PathVariable UUID id) {
        return SpotBookingResponse.of(views.of(access.exit(user(), id)));
    }

    private ScanResponse response(SpotAccessService.Found found) {
        return new ScanResponse(SpotBookingResponse.of(views.of(found.booking())), found.action());
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
