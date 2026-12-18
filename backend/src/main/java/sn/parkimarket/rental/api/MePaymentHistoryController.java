package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.PaymentHistoryService;

/** F-CLI-50 : paiements, remboursements et cautions du client. Reste ouvert même si un mode de paiement est fermé. */
@RestController
@RequestMapping("/api/v1/me/payment-history")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MePaymentHistory")
public class MePaymentHistoryController {

    private final PaymentHistoryService history;

    @Schema(name = "PaymentHistoryLine")
    public record Line(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID reservationId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reservationReference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long amount,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Statut du paiement, du remboursement ou de la caution")
            String status,

            @Schema(description = "Moyen de paiement ; vide pour un remboursement ou une caution")
            String channel,

            @Schema(description = "Vide pour une caution") Instant date,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "LOCATION ou VENTE ; pour une vente, reservationId est l'achat")
            String kind) {}

    @Schema(name = "PaymentHistory")
    public record History(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Line> payments,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Line> refunds,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Line> deposits) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMyPaymentHistory")
    public History history() {
        var found = history.of(CurrentUser.id().orElseThrow());
        return new History(lines(found.payments()), lines(found.refunds()), lines(found.deposits()));
    }

    private static List<Line> lines(List<PaymentHistoryService.Line> lines) {
        return lines.stream()
                .map(line -> new Line(
                        line.reservationId(),
                        line.reservationReference(),
                        line.amount(),
                        line.status(),
                        line.channel(),
                        line.date(),
                        line.kind()))
                .toList();
    }
}
