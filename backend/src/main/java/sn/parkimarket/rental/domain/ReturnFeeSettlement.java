package sn.parkimarket.rental.domain;

/** Comment les frais du retour sont réglés (RG-17). */
public enum ReturnFeeSettlement {
    /** Aucun frais. */
    AUCUN,
    /** Retenus sur la caution (plafonnés à la caution) ; le surplus se règle en espèces. */
    CAUTION,
    /** Payés en espèces à l'établissement. */
    ESPECES,
    /** Payés en ligne par le client. */
    EN_LIGNE
}
