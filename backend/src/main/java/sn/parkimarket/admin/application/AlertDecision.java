package sn.parkimarket.admin.application;

import java.util.Set;
import sn.parkimarket.admin.domain.AdminAlert;

/** Effet métier du traitement d'une alerte, fourni par le module concerné. */
public interface AlertDecision {

    /** Type d'alerte qui ne se traite qu'avec une décision. */
    String type();

    Set<String> choices();

    /** Appelé dans la transaction du traitement : une exception laisse l'alerte ouverte. */
    void apply(AdminAlert alert, String choice);

    /**
     * Variante avec le montant et le motif saisis par l'administrateur (remboursement partiel, notification des parties).
     * Par défaut, elle ignore le montant et appelle {@link #apply(AdminAlert, String)}.
     */
    default void apply(AdminAlert alert, String choice, Long amount, String note) {
        apply(alert, choice);
    }
}
