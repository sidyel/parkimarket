package sn.parkimarket.admin.domain;

/** Modules activables par l'administrateur (cahier des charges 9.7). */
public enum Feature {
    SUBSCRIPTIONS("subscriptions"),
    PROMOTIONS("promotions"),
    TENDERS("tenders"),
    IMPORTS("imports"),
    PAYMENT_SECURE("payment.secure"),
    PAYMENT_DIRECT("payment.direct");

    private final String key;

    Feature(String key) {
        this.key = key;
    }

    /** Clé dans la table {@code settings} : {@code feature.<nom>.enabled}. */
    public String settingKey() {
        return "feature." + key + ".enabled";
    }
}
