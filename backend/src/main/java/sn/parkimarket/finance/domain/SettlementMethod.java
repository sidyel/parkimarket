package sn.parkimarket.finance.domain;

public enum SettlementMethod {
    ESPECES,
    WAVE,
    ORANGE_MONEY,
    FREE_MONEY,
    VIREMENT,
    /** Rien à verser : les deux dettes se compensent exactement. */
    COMPENSATION
}
