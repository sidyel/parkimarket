package sn.parkimarket.payment.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.payment.application.PaymentService;

/** F-ADM-36 : remboursement manuel, total ou partiel, d'un paiement en ligne. Le motif est obligatoire et audité. */
@RestController
@RequestMapping("/api/v1/admin/payments/{reference}/refund")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminRefunds")
public class AdminRefundController {

    private final PaymentService payments;

    @Schema(name = "ManualRefundRequest")
    public record Request(
            @Min(1) @Schema(description = "FCFA ; vide : tout ce qui reste à rembourser")
            Long amount,

            @NotBlank @Size(min = 3, max = 300) String reason) {}

    @Schema(name = "ManualRefundResult")
    public record Result(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean succeeded,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long refundedTotal) {}

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "refundPayment")
    public Result refund(@PathVariable String reference, @Valid @RequestBody Request request, HttpServletRequest http) {
        var outcome = payments.manualRefund(
                CurrentUser.id().orElseThrow(), reference, request.amount(), request.reason(), http.getRemoteAddr());
        return new Result(reference, outcome.status().name(), outcome.succeeded(), outcome.refundedTotal());
    }
}
