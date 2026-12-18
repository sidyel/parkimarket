package sn.parkimarket.sale.domain;

/** Réservation d'achat (9.6). */
public enum PurchaseStatus {
    ACOMPTE_EN_ATTENTE,
    BLOQUEE,
    CONCLUE,
    EXPIREE,
    ANNULEE;

    /** Le véhicule est tenu pour ce client. */
    public boolean holds() {
        return this == ACOMPTE_EN_ATTENTE || this == BLOQUEE;
    }
}
