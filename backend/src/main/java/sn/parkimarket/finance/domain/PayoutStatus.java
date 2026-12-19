package sn.parkimarket.finance.domain;

public enum PayoutStatus {
    A_REVERSER,
    REVERSE,
    /** Bloqué par un litige : ni payé ni compté tant que l'administrateur n'a pas décidé (F-ADM-40). */
    BLOQUE,
    /** Retiré par la décision d'un litige. */
    ANNULE
}
