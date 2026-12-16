package sn.parkimarket.finance.domain;

public enum SettlementDirection {
    PLATEFORME_VERSE,
    PROPRIETAIRE_VERSE;

    public SettlementDirection opposite() {
        return this == PLATEFORME_VERSE ? PROPRIETAIRE_VERSE : PLATEFORME_VERSE;
    }
}
