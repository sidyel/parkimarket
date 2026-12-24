package sn.parkimarket.finance.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import sn.parkimarket.user.application.AccountEraser;

/** F-CLI-06 : les coordonnées de reversement (numéro de compte, titulaire) sont effacées ; les reversements passés restent. */
@Component
@RequiredArgsConstructor
class PayoutAccountEraser implements AccountEraser {

    private final JdbcClient jdbc;

    @Override
    public void erase(UUID userId) {
        jdbc.sql("DELETE FROM payout_accounts WHERE owner_id = :user")
                .param("user", userId)
                .update();
    }
}
