package sn.parkimarket.sale.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import sn.parkimarket.sale.application.PurchaseService;

/** F-CLI-33 à F-CLI-35 : « Mes achats ». */
@RestController
@RequestMapping("/api/v1/me/purchases")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MePurchase")
public class MePurchaseController {

    private final PurchaseService purchases;

    @Schema(name = "PurchaseBlockRequest")
    public record BlockInput(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID listingId,

            @Schema(description = "Le client a lu les conditions du blocage (acompte conservé en cas de désistement)")
            boolean termsAccepted) {}

    @Schema(name = "CashAnswerRequest")
    public record CashAnswer(boolean paid) {}

    @Schema(name = "PurchaseDisputeRequest")
    public record Dispute(@Size(max = 300) String reason) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyPurchases")
    public List<PurchaseResponse> list() {
        return PurchaseResponse.of(purchases, purchases.ofClient(user()), false);
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMyPurchase")
    public PurchaseResponse get(@PathVariable UUID id) {
        return PurchaseResponse.of(purchases, purchases.oneOfMine(user(), id), false);
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "blockVehicle", summary = "Bloquer le véhicule pour l'acheter (F-CLI-33)")
    public PurchaseResponse block(@Valid @RequestBody BlockInput input) {
        return PurchaseResponse.of(purchases, purchases.block(user(), input.listingId(), input.termsAccepted()), false);
    }

    @PostMapping(value = "/{id}/desist", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "desistPurchase", summary = "Renoncer à l'achat (RG-31)")
    public PurchaseResponse desist(@PathVariable UUID id) {
        return PurchaseResponse.of(purchases, purchases.desistByClient(user(), id), false);
    }

    @PostMapping(value = "/{id}/contest-desist", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "contestDesist", summary = "Contester un désistement déclaré par l'établissement (RG-31)")
    public PurchaseResponse contestDesist(@PathVariable UUID id) {
        return PurchaseResponse.of(purchases, purchases.contestDesist(user(), id), false);
    }

    @PostMapping(
            value = "/{id}/cash-answer",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "answerPurchaseCash", summary = "« Avez-vous bien payé ? » (8.4)")
    public PurchaseResponse cashAnswer(@PathVariable UUID id, @Valid @RequestBody CashAnswer answer) {
        purchases.confirmCash(user(), id, answer.paid());
        return PurchaseResponse.of(purchases, purchases.oneOfMine(user(), id), false);
    }

    @PostMapping(value = "/{id}/keys", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "confirmKeys", summary = "« J'ai reçu les clés » (F-CLI-35)")
    public PurchaseResponse keys(@PathVariable UUID id) {
        return PurchaseResponse.of(purchases, purchases.confirmKeys(user(), id), false);
    }

    @PostMapping(
            value = "/{id}/dispute",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "disputeHandover", summary = "« Je conteste » (F-CLI-35)")
    public PurchaseResponse dispute(@PathVariable UUID id, @Valid @RequestBody Dispute dispute) {
        return PurchaseResponse.of(purchases, purchases.dispute(user(), id, dispute.reason()), false);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
