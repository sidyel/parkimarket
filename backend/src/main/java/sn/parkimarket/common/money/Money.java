package sn.parkimarket.common.money;

/**
 * Calculs sur les montants en FCFA (RG-01) : entiers, sans décimales. Un taux s'écrit en points de base
 * (1 000 = 10 %, 250 = 2,5 %), pour ne jamais passer par un nombre à virgule.
 */
public final class Money {

    /** 100 % en points de base. */
    public static final int FULL_RATE = 10_000;

    private Money() {}

    /**
     * Part d'un montant, arrondie à l'unité inférieure (RG-01).
     *
     * @param rateBp taux en points de base, de 0 à 10 000
     */
    public static long share(long amount, int rateBp) {
        if (amount < 0) {
            throw new IllegalArgumentException("Montant négatif : " + amount);
        }
        if (rateBp < 0 || rateBp > FULL_RATE) {
            throw new IllegalArgumentException("Taux hors de 0 à 100 % : " + rateBp);
        }
        return Math.multiplyExact(amount, (long) rateBp) / FULL_RATE;
    }
}
