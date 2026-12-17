package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.ReceiptService;
import sn.parkimarket.rental.application.StatementService;

/** Reçu côté établissement (F-PRO-34, propriétaire et gestionnaires) et relevé (F-PRO-61, propriétaire seulement). */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerStatements")
public class OwnerStatementController {

    private final StatementService statements;
    private final ReceiptService receipts;

    @Schema(name = "StatementLine")
    public record Line(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant date,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reservation,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String payment,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String channel,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA, hors frais de service")
            long gross,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long commission,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long net) {}

    @Schema(name = "Statement")
    public record Statement(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            LocalDate from,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            LocalDate to,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Line> lines,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long gross,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long commission,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long net) {}

    @PreAuthorize("hasRole('OWNER')")
    @GetMapping(value = "/parkings/{parkingId}/statement", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getParkingStatement", summary = "Relevé : brut, commission, net (F-PRO-61)")
    public Statement statement(
            @PathVariable UUID parkingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        var found = statements.of(user(), parkingId, from, to);
        return new Statement(
                found.from(),
                found.to(),
                found.lines().stream()
                        .map(line -> new Line(
                                line.date(),
                                line.reservation(),
                                line.payment(),
                                line.channel(),
                                line.gross(),
                                line.commission(),
                                line.net()))
                        .toList(),
                found.gross(),
                found.commission(),
                found.net());
    }

    @PreAuthorize("hasRole('OWNER')")
    @GetMapping(value = "/parkings/{parkingId}/statement.pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(operationId = "downloadParkingStatement", summary = "Le même relevé en PDF (F-PRO-61)")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PDF_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> statementPdf(
            @PathVariable UUID parkingId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return MeReceiptController.PdfResponses.of("releve.pdf", statements.pdf(user(), parkingId, from, to));
    }

    @GetMapping(value = "/reservations/{id}/receipt", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(operationId = "downloadReservationReceipt", summary = "Reçu PDF d'une réservation (F-PRO-34)")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PDF_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        return MeReceiptController.PdfResponses.of(receipts.forEstablishment(user(), id));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
