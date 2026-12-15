package sn.parkimarket.payment.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.payment.application.PaymentWebhookService;

/**
 * Notification de l'agrégateur (SEC-07). Route publique, protégée par la signature. Volontairement sans
 * {@code @RequiresFeature} : désactiver le paiement sécurisé ne doit pas perdre les paiements déjà en cours.
 */
@RestController
@RequestMapping("/api/v1/webhooks/payments")
@RequiredArgsConstructor
@Tag(name = "PaymentWebhooks")
public class PaymentWebhookController {

    private final PaymentWebhookService webhooks;

    @Schema(name = "WebhookResult")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PaymentWebhookService.Result result) {}

    @PostMapping(value = "/{provider}", consumes = MediaType.ALL_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "receivePaymentWebhook", summary = "Notification de l'agrégateur de paiement")
    public Response receive(
            @PathVariable String provider,
            @RequestHeader(value = "X-Signature", required = false) String signature,
            @RequestBody byte[] body) {
        return new Response(webhooks.handle(provider, body, signature));
    }
}
