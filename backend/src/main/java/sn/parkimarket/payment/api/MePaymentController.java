package sn.parkimarket.payment.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.RequiresFeature;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.TransactionType;

/**
 * Paiement en ligne d'une réservation de location (8.6). Démarrer un paiement est fermé quand le paiement sécurisé est
 * désactivé (9.7) ; lire ses paiements existants reste possible.
 */
@RestController
@RequestMapping("/api/v1/me/payments")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MePayments")
public class MePaymentController {

    private final PaymentService payments;

    @Schema(name = "InitiatePaymentRequest")
    public record InitiateRequest(
            @NotNull @Schema(description = "Réservation à payer")
            UUID reservationId,

            @NotNull PaymentChannel channel,

            @Schema(description = "LOCATION par défaut ; VENTE pour l'acompte ou le solde d'un achat")
            TransactionType transactionType) {}

    @RequiresFeature(Feature.PAYMENT_SECURE)
    @PostMapping(
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE,
            value = "/initiate")
    @Operation(
            operationId = "initiatePayment",
            summary = "Démarre le paiement en ligne ; le même appel répété avec la même clé renvoie le même paiement")
    public PaymentResponse initiate(
            @RequestHeader("Idempotency-Key") @Size(min = 8, max = 100) @Pattern(regexp = "[A-Za-z0-9_.:-]+")
                    String idempotencyKey,
            @Valid @RequestBody InitiateRequest request) {
        return PaymentResponse.of(payments.initiate(
                user(),
                request.transactionType() == null ? TransactionType.LOCATION : request.transactionType(),
                request.reservationId(),
                request.channel(),
                idempotencyKey));
    }

    @GetMapping(value = "/{reference}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getPayment")
    public PaymentResponse get(@PathVariable String reference) {
        return PaymentResponse.of(payments.get(user(), reference));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
