package sn.parkimarket.payment.application;

import java.time.Clock;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AlertDecision;
import sn.parkimarket.admin.domain.AdminAlert;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.payment.infrastructure.PaymentRepository;

/**
 * 8.4 : ce que décide l'administrateur quand un client conteste un encaissement. Décision provisoire, en attendant les
 * litiges du lot 5.
 */
@Component
@RequiredArgsConstructor
public class CashDisputeDecision implements AlertDecision {

    static final String UNBLOCK = "DEBLOQUER_COMMISSION";
    static final String CANCEL = "ANNULER_COMMISSION";

    private final PaymentRepository payments;
    private final CommissionService commissions;
    private final Clock clock;
    private final org.springframework.context.ApplicationEventPublisher events;

    @Override
    public String type() {
        return "CASH_PAYMENT_DISPUTED";
    }

    @Override
    public Set<String> choices() {
        return Set.of(UNBLOCK, CANCEL);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void apply(AdminAlert alert, String choice) {
        var payment = payments.findById(alert.getEntityId()).orElseThrow();
        if (CANCEL.equals(choice)) {
            commissions.cancel(payment.getId());
            payment.rejectReceipt(clock.instant());
            events.publishEvent(new CashReceiptCancelled(payment.getTransactionType(), payment.getTransactionId()));
        } else {
            commissions.unblock(payment.getId());
        }
    }
}
