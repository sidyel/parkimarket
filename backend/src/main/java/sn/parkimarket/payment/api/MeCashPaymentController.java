package sn.parkimarket.payment.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.RequiresFeature;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.payment.application.PaymentService;

/** 8.4, étape 5 : « Avez-vous bien payé X FCFA ? ». Un « non » alerte l'administrateur et bloque la commission. */
@RestController
@RequestMapping("/api/v1/me/payments/{reference}/cash-confirmation")
@PreAuthorize("isAuthenticated()")
@RequiresFeature(Feature.PAYMENT_DIRECT)
@RequiredArgsConstructor
@Tag(name = "MeCashPayments")
public class MeCashPaymentController {

    private final PaymentService payments;

    @Schema(name = "CashConfirmationRequest")
    public record Request(
            @NotNull @Schema(description = "Vrai si le client a bien payé ce montant")
            Boolean paid) {}

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "confirmCashPayment")
    public PaymentResponse confirm(@PathVariable String reference, @Valid @RequestBody Request request) {
        UUID user = CurrentUser.id().orElseThrow();
        return PaymentResponse.of(payments.confirmCash(user, reference, request.paid()));
    }
}
