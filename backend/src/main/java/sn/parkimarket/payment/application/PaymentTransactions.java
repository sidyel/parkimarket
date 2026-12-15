package sn.parkimarket.payment.application;

import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.payment.domain.TransactionType;

/**
 * Ce qu'un module attend du paiement de ses transactions : la réservation de location implémente ce port. Le module
 * paiement ne connaît ainsi aucun autre module.
 */
public interface PaymentTransactions {

    enum PaidOutcome {
        /** La transaction passe à l'état payé. */
        PAID,
        /** Paiement arrivé après l'expiration, véhicule encore libre : la transaction est rétablie. */
        REINSTATED,
        /** Paiement arrivé trop tard et plus rien à acheter : il faut rembourser. */
        REFUND_REQUIRED
    }

    /** @param amount montant à payer, figé sur la transaction */
    record Payable(
            UUID parkingId,
            long amount,
            String description,
            Instant expiresAt,
            sn.parkimarket.payment.domain.PaymentPurpose purpose) {}

    TransactionType type();

    /**
     * La transaction de ce payeur, prête à être payée.
     *
     * @throws sn.parkimarket.common.error.ApiException 404 si elle n'est pas à lui, 409 si elle n'est plus payable
     */
    Payable payable(UUID transactionId, UUID payerId, Instant now);

    PaidOutcome onPaid(UUID transactionId);

    /** Paiement échoué : la transaction ne sera pas payée. */
    void onFailed(UUID transactionId);
}
