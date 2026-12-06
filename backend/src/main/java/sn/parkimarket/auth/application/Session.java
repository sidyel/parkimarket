package sn.parkimarket.auth.application;

import java.time.Instant;
import sn.parkimarket.user.domain.User;

/** Connexion ouverte (F-CLI-02). */
public record Session(
        User user, String accessToken, Instant accessExpiresAt, String refreshToken, Instant refreshExpiresAt) {

    /** Les jetons ne vont jamais dans un journal (SEC-10). */
    @Override
    public String toString() {
        return "Session[user=" + user.getId() + "]";
    }
}
