package sn.parkimarket.auth.application;

import java.time.Duration;

/**
 * Code de réinitialisation à envoyer. Les coordonnées absentes sont {@code null}.
 *
 * @param phone numéro recevant un SMS
 * @param email adresse prouvée, destinataire principal ou en copie
 */
record PasswordResetCodeIssued(String phone, String email, String code, Duration validity) {

    /** Le code ne va jamais dans un journal (SEC-10). */
    @Override
    public String toString() {
        return "PasswordResetCodeIssued[…]";
    }
}
