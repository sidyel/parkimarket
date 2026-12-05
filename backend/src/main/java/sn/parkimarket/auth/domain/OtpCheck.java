package sn.parkimarket.auth.domain;

/** Résultat d'un essai de code (SEC-05). */
public enum OtpCheck {
    ACCEPTED,
    WRONG,
    EXPIRED,
    TOO_MANY_ATTEMPTS
}
