package sn.parkimarket.finance.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.finance.application.SettlementService;
import sn.parkimarket.finance.domain.SettlementDirection;
import sn.parkimarket.finance.domain.SettlementMethod;

/** F-ADM-33, F-ADM-34 : enregistrer un règlement (avec compensation), le prévisualiser, le corriger. */
@RestController
@RequestMapping("/api/v1/admin")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminSettlements")
public class AdminSettlementController {

    private final SettlementService settlements;
    private final sn.parkimarket.finance.application.SettlementSheetService sheets;

    @GetMapping(value = "/settlements/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "getSettlementSheet",
            summary = "Fiche d'un règlement : transactions soldées, justificatifs")
    public SettlementSheetResponse sheet(@PathVariable UUID id) {
        return SettlementSheetResponse.of(sheets.sheet(null, id));
    }

    @PostMapping(
            value = "/settlements/{id}/documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "addSettlementDocument", summary = "Ajoute un justificatif, en stockage privé")
    public SettlementSheetResponse addDocument(
            @PathVariable UUID id,
            @org.springframework.web.bind.annotation.RequestPart("file")
                    org.springframework.web.multipart.MultipartFile file,
            HttpServletRequest http)
            throws java.io.IOException {
        sheets.addDocument(CurrentUser.id().orElseThrow(), id, file.getBytes(), http.getRemoteAddr());
        return SettlementSheetResponse.of(sheets.sheet(null, id));
    }

    @GetMapping(value = "/settlements/{id}/documents/{documentId}")
    @Operation(operationId = "downloadSettlementDocument")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            content =
                    @io.swagger.v3.oas.annotations.media.Content(
                            mediaType = "application/octet-stream",
                            schema = @Schema(type = "string", format = "binary")))
    public org.springframework.http.ResponseEntity<byte[]> document(
            @PathVariable UUID id, @PathVariable UUID documentId) {
        return SettlementSheetResponse.file(sheets.document(null, id, documentId));
    }

    @Schema(name = "SettlementPreview")
    public record PreviewResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long platformOwes,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long ownerOwes,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long net,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String direction,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long amount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int payouts,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int commissions) {}

    @Schema(name = "SettlementInput")
    public record Input(
            @NotNull SettlementDirection direction,

            @NotNull @Min(0) @Schema(description = "FCFA, égal au solde net")
            Long amount,

            @NotNull SettlementMethod method,

            @Size(max = 100) @Schema(description = "Facultatif")
            String reference,

            @Size(max = 300) @Schema(description = "Facultatif")
            String note) {}

    @Schema(name = "SettlementReversalInput")
    public record ReversalInput(
            @NotBlank @Size(min = 3, max = 300) String reason) {}

    @GetMapping(value = "/owners/{ownerId}/settlement-preview", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "previewSettlement", summary = "Ce qu'un règlement solderait maintenant")
    public PreviewResponse preview(@PathVariable UUID ownerId) {
        var preview = settlements.preview(ownerId);
        return new PreviewResponse(
                preview.platformOwes(),
                preview.ownerOwes(),
                preview.net(),
                preview.direction().name(),
                preview.amount(),
                preview.payouts(),
                preview.commissions());
    }

    @PostMapping(
            value = "/owners/{ownerId}/settlements",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "recordSettlement")
    public SettlementResponse record(
            @PathVariable UUID ownerId, @Valid @RequestBody Input input, HttpServletRequest http) {
        return SettlementResponse.of(
                settlements.record(
                        CurrentUser.id().orElseThrow(),
                        ownerId,
                        input.direction(),
                        input.amount(),
                        input.method(),
                        input.reference(),
                        input.note(),
                        http.getRemoteAddr()),
                false);
    }

    @PostMapping(
            value = "/settlements/{id}/reverse",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "reverseSettlement", summary = "Règlement inverse qui corrige une erreur")
    public SettlementResponse reverse(
            @PathVariable UUID id, @Valid @RequestBody ReversalInput input, HttpServletRequest http) {
        return SettlementResponse.of(
                settlements.reverse(CurrentUser.id().orElseThrow(), id, input.reason(), http.getRemoteAddr()), false);
    }

    @GetMapping(value = "/owners/{ownerId}/settlements", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listOwnerSettlements")
    public List<SettlementResponse> list(@PathVariable UUID ownerId) {
        return settlements.of(ownerId).stream()
                .map(settlement -> SettlementResponse.of(settlement, settlements.isReversed(settlement.getId())))
                .toList();
    }
}
