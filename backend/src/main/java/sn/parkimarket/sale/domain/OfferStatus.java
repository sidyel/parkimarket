package sn.parkimarket.sale.domain;

/** Cycle d'une offre de prix (F-CLI-32). */
public enum OfferStatus {
    EN_ATTENTE,
    CONTRE_OFFRE,
    ACCEPTEE,
    REFUSEE,
    EXPIREE,
    ANNULEE;

    public boolean open() {
        return this == EN_ATTENTE || this == CONTRE_OFFRE;
    }
}
