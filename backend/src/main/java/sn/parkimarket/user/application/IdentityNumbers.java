package sn.parkimarket.user.application;

/** SEC-10 : un numéro de pièce ne sort jamais en entier, seuls les 4 derniers caractères restent visibles. */
public final class IdentityNumbers {

    private static final int VISIBLE = 4;
    private static final char MASK = '•';

    private IdentityNumbers() {}

    public static String mask(String number) {
        if (number == null || number.isBlank()) {
            return null;
        }
        String value = number.strip();
        if (value.length() <= VISIBLE) {
            return String.valueOf(MASK).repeat(value.length());
        }
        return String.valueOf(MASK).repeat(value.length() - VISIBLE) + value.substring(value.length() - VISIBLE);
    }
}
