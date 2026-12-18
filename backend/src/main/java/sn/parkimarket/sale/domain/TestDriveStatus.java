package sn.parkimarket.sale.domain;

/** Cycle d'une demande d'essai (F-CLI-31). */
public enum TestDriveStatus {
    DEMANDEE,
    AUTRE_DATE,
    CONFIRMEE,
    REFUSEE,
    ANNULEE;

    public boolean open() {
        return this == DEMANDEE || this == AUTRE_DATE;
    }
}
