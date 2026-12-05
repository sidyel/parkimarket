package sn.parkimarket.auth.application;

/** Rappelle à l'utilisateur où le code est parti sans réafficher la coordonnée entière. */
final class Masking {

    private static final int PREFIX = 4;
    private static final int SUFFIX = 2;

    private Masking() {}

    static String phone(String e164) {
        return e164.substring(0, PREFIX)
                + "•".repeat(e164.length() - PREFIX - SUFFIX)
                + e164.substring(e164.length() - SUFFIX);
    }

    static String email(String address) {
        int at = address.indexOf('@');
        return address.charAt(0) + "•••" + address.substring(at);
    }
}
