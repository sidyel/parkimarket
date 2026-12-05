package sn.parkimarket.auth.domain;

import java.nio.charset.StandardCharsets;

/** SEC-01 : longueur minimale (paramétrable), au moins une lettre et un chiffre. */
public record PasswordPolicy(int minLength) {

    /** BCrypt ignore tout ce qui dépasse 72 octets : un mot de passe plus long est refusé. */
    public static final int MAX_BYTES = 72;

    public boolean accepts(String password) {
        return password != null
                && password.codePointCount(0, password.length()) >= minLength
                && password.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES
                && password.codePoints().anyMatch(Character::isLetter)
                && password.codePoints().anyMatch(Character::isDigit);
    }
}
