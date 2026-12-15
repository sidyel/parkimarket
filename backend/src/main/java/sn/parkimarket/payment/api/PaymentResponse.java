package sn.parkimarket.payment.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.PaymentStatus;

@Schema(name = "Payment")
public record PaymentResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reference,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID reservationId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentStatus status,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA")
        long amount,

        PaymentChannel channel,

        @Schema(description = "Page de paiement de l'agrégateur")
        String checkoutUrl,

        @Schema(description = "Heure limite pour payer") Instant expiresAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    static PaymentResponse of(PaymentService.View view) {
        return new PaymentResponse(
                view.reference(),
                view.transactionId(),
                view.status(),
                view.amount(),
                view.channel(),
                view.checkoutUrl(),
                view.expiresAt(),
                view.createdAt());
    }
}
