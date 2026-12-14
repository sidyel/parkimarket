package sn.parkimarket.parking.domain;

public enum DocumentType {
    NINEA,
    RCCM,
    CNI_GERANT,
    AUTRE;

    /** NINEA et RCCM : facultatifs, contrôlés pour le badge « vérifié ». */
    public boolean supportsBadge() {
        return this == NINEA || this == RCCM;
    }
}
