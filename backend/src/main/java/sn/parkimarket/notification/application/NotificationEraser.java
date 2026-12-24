package sn.parkimarket.notification.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import sn.parkimarket.user.application.AccountEraser;

/** F-CLI-06 : les notifications et les préférences d'un compte supprimé disparaissent. */
@Component
@RequiredArgsConstructor
class NotificationEraser implements AccountEraser {

    private final JdbcClient jdbc;

    @Override
    public void erase(UUID userId) {
        jdbc.sql("DELETE FROM notifications WHERE user_id = :user")
                .param("user", userId)
                .update();
        jdbc.sql("DELETE FROM notification_preferences WHERE user_id = :user")
                .param("user", userId)
                .update();
    }
}
