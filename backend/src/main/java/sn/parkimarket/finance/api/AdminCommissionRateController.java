package sn.parkimarket.finance.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.finance.application.CommissionRateService;
import sn.parkimarket.finance.application.CommissionRateService.Entry;
import sn.parkimarket.finance.domain.CommissionType;

/** F-ADM-31 : taux par défaut par type de transaction, taux particulier par établissement, historique. */
@RestController
@RequestMapping("/api/v1/admin/commission-rates")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminCommissionRates")
public class AdminCommissionRateController {

    private final CommissionRateService rates;

    @Schema(name = "CommissionRate")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            CommissionType transactionType,

            @Schema(description = "Absent pour le taux par défaut")
            UUID parkingId,

            String parkingName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Points de base : 1 000 = 10 %")
            int rateBp,

            @Schema(description = "Plafond de la commission, vente seulement")
            Long cap,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant validFrom,

            @Schema(description = "Absent tant que le taux est en vigueur")
            Instant validTo,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            CommissionRateService.Status status) {

        static Response of(Entry entry) {
            return new Response(
                    entry.id(),
                    entry.type(),
                    entry.parkingId(),
                    entry.parkingName(),
                    entry.rateBp(),
                    entry.cap(),
                    entry.validFrom(),
                    entry.validTo(),
                    entry.status());
        }
    }

    @Schema(name = "CommissionRateRequest")
    public record Request(
            @NotNull CommissionType transactionType,

            @Schema(description = "Absent : taux par défaut")
            UUID parkingId,

            @NotNull @Min(0) @Max(10_000) @Schema(description = "Points de base : 1 000 = 10 %")
            Integer rateBp,

            @Positive Long cap,

            @Schema(description = "Absente : le taux s'applique tout de suite")
            Instant effectiveFrom) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "listCommissionRates",
            summary = "Taux en vigueur et programmés ; avec history, les taux terminés aussi")
    public List<Response> list(
            @RequestParam(required = false) CommissionType type,
            @RequestParam(required = false) UUID parkingId,
            @RequestParam(defaultValue = "false") boolean history) {
        return rates.list(type, parkingId, history).stream().map(Response::of).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(
            operationId = "createCommissionRate",
            summary = "Nouveau taux, appliqué tout de suite ou à une date d'effet future")
    public Response create(@Valid @RequestBody Request request, @Parameter(hidden = true) HttpServletRequest http) {
        return Response.of(rates.create(
                request.transactionType(),
                request.parkingId(),
                request.rateBp(),
                request.cap(),
                request.effectiveFrom(),
                http.getRemoteAddr()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(
            operationId = "removeCommissionRate",
            summary = "Retire un taux programmé, ou met fin au taux propre à un établissement")
    public void remove(@PathVariable UUID id, @Parameter(hidden = true) HttpServletRequest http) {
        rates.remove(id, http.getRemoteAddr());
    }
}
