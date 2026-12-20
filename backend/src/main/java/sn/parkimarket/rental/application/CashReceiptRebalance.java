package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.payment.application.CashReceiptCancelled;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/**
 * RG-21 : en mode mixte, la commission est calculée sur l'acompte et le solde reçus. Si un solde est jugé non reçu après
 * la libération de l'acompte, la commission retenue et le reversement sont recalculés.
 */
@Component
@RequiredArgsConstructor
class CashReceiptRebalance {

    private final ReservationRepository reservations;
    private final FundsReleaseService funds;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    void onCancelled(CashReceiptCancelled event) {
        if (event.transactionType() != TransactionType.LOCATION) {
            return;
        }
        reservations.lockById(event.transactionId()).ifPresent(funds::rebalance);
    }
}
