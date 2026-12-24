package sn.parkimarket.auth.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import sn.parkimarket.user.application.AccountEraser;

/** F-CLI-06 : une demande de changement d'adresse e-mail en attente (l'adresse demandée) disparaît. */
@Component
@RequiredArgsConstructor
class AuthDataEraser implements AccountEraser {

    private final JdbcClient jdbc;

    @Override
    public void erase(UUID userId) {
        jdbc.sql("DELETE FROM email_changes WHERE user_id = :user")
                .param("user", userId)
                .update();
    }
}
