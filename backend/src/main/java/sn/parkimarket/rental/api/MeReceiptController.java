package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.ReceiptService;

/** Reçu PDF d'une réservation, pour son client (F-CLI-24, F-CLI-50). */
@RestController
@RequestMapping("/api/v1/me/reservations")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeReceipts")
public class MeReceiptController {

    private final ReceiptService receipts;

    @GetMapping(value = "/{id}/receipt", produces = MediaType.APPLICATION_PDF_VALUE)
    @Operation(operationId = "downloadMyReceipt", summary = "Reçu PDF d'une de mes réservations")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PDF_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> receipt(@PathVariable UUID id) {
        return PdfResponses.of(receipts.forClient(CurrentUser.id().orElseThrow(), id));
    }

    static final class PdfResponses {

        private PdfResponses() {}

        static ResponseEntity<byte[]> of(ReceiptService.Receipt receipt) {
            return of(receipt.filename(), receipt.pdf());
        }

        static ResponseEntity<byte[]> of(String filename, byte[] pdf) {
            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                    .body(pdf);
        }
    }
}
