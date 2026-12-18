package sn.parkimarket.sale.application;

import java.util.Set;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AlertDecision;
import sn.parkimarket.admin.domain.AdminAlert;

/**
 * 13.2 « décision rendue » : ce que décide l'administrateur sur une remise contestée ou un désistement contesté. Le même
 * mécanisme servira aux litiges du lot 5.
 */
public final class PurchaseDecisions {

    private PurchaseDecisions() {}

    abstract static class Base implements AlertDecision {

        private final PurchaseService purchases;

        Base(@org.springframework.context.annotation.Lazy PurchaseService purchases) {
            this.purchases = purchases;
        }

        @Override
        public Set<String> choices() {
            return Set.of(PurchaseService.RELEASE, PurchaseService.REFUND);
        }

        @Override
        public void apply(AdminAlert alert, String choice) {
            throw new IllegalStateException("Le motif est obligatoire");
        }

        @Override
        @Transactional(propagation = Propagation.MANDATORY)
        public void apply(AdminAlert alert, String choice, Long amount, String note) {
            purchases.decide(alert.getEntityId(), choice, amount, note);
        }
    }

    /** Le client conteste la remise du véhicule. */
    @Component
    public static class Dispute extends Base {
        Dispute(@org.springframework.context.annotation.Lazy PurchaseService purchases) {
            super(purchases);
        }

        @Override
        public String type() {
            return PurchaseService.DISPUTED;
        }
    }

    /** Le client conteste le désistement déclaré par l'établissement. */
    @Component
    public static class Contest extends Base {
        Contest(@org.springframework.context.annotation.Lazy PurchaseService purchases) {
            super(purchases);
        }

        @Override
        public String type() {
            return PurchaseService.DESIST_CONTESTED;
        }
    }
}
