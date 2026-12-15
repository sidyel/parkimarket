package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.application.PaymentWebhookService;
import sn.parkimarket.payment.domain.Payment;
import sn.parkimarket.payment.infrastructure.MockPaymentGateway;
import sn.parkimarket.rental.application.ReservationExpiryService;

/**
 * Développement seulement (faux agrégateur) : le payeur simule le résultat de son paiement en ligne. Le webhook est
 * réellement signé et traité, comme celui d'un vrai agrégateur. Absent dès que le fournisseur n'est plus « mock ».
 */
@RestController
@RequestMapping("/api/v1/dev/payments")
@PreAuthorize("isAuthenticated()")
@ConditionalOnProperty(name = "app.payment.provider", havingValue = "mock")
@RequiredArgsConstructor
@Tag(name = "DevPayments")
public class DevPaymentSimulatorController {

    public enum Outcome {
        SUCCESS,
        FAILURE,
        /** La réservation expire, puis le paiement aboutit : le cas du paiement tardif. */
        LATE_SUCCESS
    }

    @Schema(name = "SimulatePaymentRequest")
    public record Request(@NotNull Outcome outcome) {}

    private final PaymentService payments;
    private final PaymentWebhookService webhooks;
    private final MockPaymentGateway gateway;
    private final ReservationExpiryService expiry;

    @PostMapping(
            value = "/{reference}/simulate",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "simulatePayment",
            summary = "Simule un succès, un échec ou un paiement tardif (développement)")
    public PaymentWebhookService.Result simulate(@PathVariable String reference, @Valid @RequestBody Request request) {
        Payment payment = payments.owned(CurrentUser.id().orElseThrow(), reference);
        if (request.outcome() == Outcome.LATE_SUCCESS) {
            expiry.expireNow(payment.getTransactionId());
        }
        var event = request.outcome() == Outcome.FAILURE
                ? gateway.fail(payment.getProviderRef())
                : gateway.succeed(payment.getProviderRef());
        return webhooks.handle(MockPaymentGateway.PROVIDER, event.body(), event.signature());
    }
}
