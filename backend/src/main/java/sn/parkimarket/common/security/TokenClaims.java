package sn.parkimarket.common.security;

/** Contenu des jetons d'accès (SEC-02). */
public final class TokenClaims {

    public static final String ISSUER = "parkimarket";
    public static final String ROLES = "roles";
    /** Présent tant que le compte doit changer son mot de passe. */
    public static final String PASSWORD_CHANGE = "pwd_change";

    private TokenClaims() {}
}
