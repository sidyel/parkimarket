package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.CounterReservationService;

/** F-PRO-35, F-PRO-36 : la réservation au guichet et le scan du QR code d'un client. */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerCounter")
public class OwnerCounterController {

    private final CounterReservationService counter;

    @Schema(name = "CounterReservationRequest")
    public record CounterRequest(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "L'annonce de location")
            UUID listingId,

            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Heure de Dakar")
            LocalDateTime start,

            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Heure de Dakar")
            LocalDateTime end,

            @NotBlank @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Téléphone avec indicatif")
            String phone,

            @Size(max = 120) @Schema(description = "Nom du client, facultatif")
            String clientName,

            @Schema(description = "Avec chauffeur ; faux si omis")
            Boolean withChauffeur,

            List<Integer> optionPositions) {}

    @Schema(name = "CounterReservation")
    public record CounterResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Le compte du client vient d'être créé")
            boolean newAccount) {}

    @Schema(name = "ScanRequest")
    public record ScanRequest(
            @NotBlank @Size(max = 100) @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String code) {}

    @Schema(name = "ScanResult")
    public record ScanResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID reservationId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String clientName) {}

    @PostMapping(
            value = "/reservations/counter",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "createCounterReservation",
            summary = "Réservation au guichet : seul le téléphone du client est obligatoire")
    public CounterResponse create(@Valid @RequestBody CounterRequest request) {
        var created = counter.create(
                CurrentUser.id().orElseThrow(),
                new CounterReservationService.Request(
                        request.listingId(),
                        request.start(),
                        request.end(),
                        request.phone(),
                        request.clientName(),
                        Boolean.TRUE.equals(request.withChauffeur()),
                        request.optionPositions()));
        return new CounterResponse(
                created.reservation().getId(), created.reservation().getReference(), created.newAccount());
    }

    @PostMapping(
            value = "/parkings/{parkingId}/qr/scan",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "scanReservationQr", summary = "Scan du QR code d'un client de cet établissement")
    public ScanResponse scan(@PathVariable UUID parkingId, @Valid @RequestBody ScanRequest request) {
        var scanned = counter.scan(CurrentUser.id().orElseThrow(), parkingId, request.code());
        return new ScanResponse(
                scanned.reservation().getId(),
                scanned.reservation().getReference(),
                scanned.reservation().getStatus().name(),
                scanned.clientName());
    }
}
