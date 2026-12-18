package sn.parkimarket.sale.application;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.payment.application.PaymentTransactions;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.sale.domain.PurchaseHold;
import sn.parkimarket.sale.domain.PurchaseStatus;
import sn.parkimarket.sale.infrastructure.PurchaseHoldRepository;

/** Le paiement en ligne d'un achat : l'acompte du blocage, puis le solde si le client le règle en ligne (8.1). */
@Component
public class PurchasePayments implements PaymentTransactions {

    public static final String NOT_PAYABLE = "PURCHASE_NOT_PAYABLE";

    private final PurchaseHoldRepository holds;
    private final PurchaseService purchases;

    /** Paresseux : le service des achats appelle le paiement, qui connaît ce port (pas de cycle au démarrage). */
    public PurchasePayments(
            PurchaseHoldRepository holds, @org.springframework.context.annotation.Lazy PurchaseService purchases) {
        this.holds = holds;
        this.purchases = purchases;
    }

    @Override
    public TransactionType type() {
        return TransactionType.VENTE;
    }

    @Override
    @Transactional(readOnly = true)
    public Payable payable(UUID transactionId, UUID payerId, Instant now) {
        PurchaseHold hold = holds.findById(transactionId)
                .filter(found -> found.getClientId().equals(payerId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (hold.getStatus() == PurchaseStatus.ACOMPTE_EN_ATTENTE
                && hold.getPaymentExpiresAt() != null
                && hold.getPaymentExpiresAt().isAfter(now)) {
            return new Payable(
                    hold.getParkingId(),
                    hold.getDepositAmount(),
                    "Acompte du blocage",
                    hold.getPaymentExpiresAt(),
                    PaymentPurpose.ACOMPTE);
        }
        if (hold.getStatus() == PurchaseStatus.CONCLUE
                && "EN_LIGNE".equals(hold.getBalanceMode())
                && !hold.balanceSettled()) {
            return new Payable(
                    hold.getParkingId(),
                    hold.getBalanceAmount(),
                    "Solde de l'achat",
                    now.plus(Duration.ofDays(1)),
                    PaymentPurpose.SOLDE);
        }
        throw new ApiException(HttpStatus.CONFLICT, NOT_PAYABLE, "Cet achat n'attend pas de paiement.");
    }

    @Override
    @Transactional
    public PaidOutcome onPaid(UUID transactionId) {
        return purchases.paid(transactionId);
    }

    @Override
    @Transactional
    public void onFailed(UUID transactionId) {
        // L'acompte non payé : le blocage est repris à l'expiration du délai ; le solde peut être repayé.
    }
}
