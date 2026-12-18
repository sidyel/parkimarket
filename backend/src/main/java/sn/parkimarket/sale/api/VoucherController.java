package sn.parkimarket.sale.api;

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
import sn.parkimarket.sale.application.PurchaseVoucherService;

/** F-CLI-34, F-CLI-35 : bon de vente PDF. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "PurchaseVoucher")
public class VoucherController {

    private final PurchaseVoucherService vouchers;

    @GetMapping(value = "/me/purchases/{id}/voucher", produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("isAuthenticated()")
    @Operation(operationId = "downloadMyVoucher", summary = "Bon de vente PDF d'un de mes achats conclus")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PDF_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> mine(@PathVariable UUID id) {
        return pdf(vouchers.forClient(CurrentUser.id().orElseThrow(), id));
    }

    @GetMapping(
            value = "/owner/parkings/{parkingId}/purchases/{id}/voucher",
            produces = MediaType.APPLICATION_PDF_VALUE)
    @PreAuthorize("hasAnyRole('OWNER','MANAGER')")
    @Operation(operationId = "downloadPurchaseVoucher", summary = "Bon de vente PDF d'une vente de l'établissement")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_PDF_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> ofParking(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return pdf(vouchers.forEstablishment(CurrentUser.id().orElseThrow(), parkingId, id));
    }

    private static ResponseEntity<byte[]> pdf(PurchaseVoucherService.Voucher voucher) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + voucher.filename() + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .body(voucher.pdf());
    }
}
