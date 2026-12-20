package sn.parkimarket.finance.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.finance.application.BalanceService;
import sn.parkimarket.finance.application.PayoutService;

/** F-PRO-62 : deux montants séparés et le solde net ; F-PRO-06 : coordonnées de reversement (facultatives). */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
@Tag(name = "OwnerBalance")
public class OwnerBalanceController {

    private final BalanceService balances;
    private final PayoutService payouts;
    private final sn.parkimarket.finance.application.CashBlockService cashBlocks;

    @Schema(name = "OwnerBalance")
    public record BalanceResponse(
            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Ce que la plateforme vous doit (paiements en ligne)")
            long platformOwes,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Ce que vous devez à la plateforme (commissions des paiements directs)")
            long ownerOwes,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Commissions contestées par un client, non réclamées")
            long blocked,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Positif : la plateforme doit verser ; négatif : vous devez")
            long net,

            @Schema(description = "Ancienneté de la plus ancienne commission due")
            Instant oldestDebt,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "F-ADM-35 : le paiement direct est coupé pour un de vos établissements")
            boolean cashBlocked) {}

    @Schema(name = "PayoutAccount")
    public record AccountResponse(String method, String account, String holderName) {}

    @Schema(name = "PayoutAccountInput")
    public record AccountInput(
            @NotBlank @Pattern(regexp = "WAVE|ORANGE_MONEY|FREE_MONEY|VIREMENT")
            String method,

            @NotBlank @Size(max = 60) String account,
            @Size(max = 120) String holderName) {}

    @GetMapping(value = "/balance", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getOwnerBalance")
    public BalanceResponse balance() {
        var balance = balances.of(CurrentUser.id().orElseThrow());
        return new BalanceResponse(
                balance.platformOwes(),
                balance.ownerOwes(),
                balance.blocked(),
                balance.net(),
                balance.oldestDebt(),
                cashBlocks.hasBlockedParking(CurrentUser.id().orElseThrow()));
    }

    @GetMapping(value = "/payout-account", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getPayoutAccount", summary = "Vide tant que rien n'est renseigné")
    public AccountResponse account() {
        return payouts.account(CurrentUser.id().orElseThrow())
                .map(account -> new AccountResponse(account.getMethod(), account.getAccount(), account.getHolderName()))
                .orElse(null);
    }

    @PutMapping(
            value = "/payout-account",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "savePayoutAccount")
    public AccountResponse save(@Valid @RequestBody AccountInput input) {
        var account = payouts.saveAccount(
                CurrentUser.id().orElseThrow(), input.method(), input.account(), input.holderName());
        return new AccountResponse(account.getMethod(), account.getAccount(), account.getHolderName());
    }
}
