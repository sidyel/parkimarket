package sn.parkimarket.admin.domain;

/** Modules activables par l'administrateur (cahier des charges 9.7). */
public enum Feature {
    SUBSCRIPTIONS("subscriptions", 6),
    PROMOTIONS("promotions", 6),
    TENDERS("tenders", 7),
    IMPORTS("imports", 8),
    PAYMENT_SECURE("payment.secure", 3),
    PAYMENT_DIRECT("payment.direct", 3);

    private final String key;
    private final int lot;

    Feature(String key, int lot) {
        this.key = key;
        this.lot = lot;
    }

    /** Lot du plan (section 16) qui construit le module. */
    public int lot() {
        return lot;
    }

    /** Clé dans la table {@code settings} : {@code feature.<nom>.enabled}. */
    public String settingKey() {
        return "feature." + key + ".enabled";
    }
}
