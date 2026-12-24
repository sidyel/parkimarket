package sn.parkimarket.tracking.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import sn.parkimarket.user.application.AccountEraser;

/** F-CLI-06 : les événements de mesure rattachés au compte disparaissent (aucune donnée n'est conservée pour Meta). */
@Component
@RequiredArgsConstructor
class MarketingEventEraser implements AccountEraser {

    private final JdbcClient jdbc;

    @Override
    public void erase(UUID userId) {
        jdbc.sql("DELETE FROM marketing_events WHERE user_id = :user")
                .param("user", userId)
                .update();
    }
}
