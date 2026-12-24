package sn.parkimarket.alert.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.alert.infrastructure.SearchAlertRepository;
import sn.parkimarket.user.application.AccountEraser;

/** F-CLI-06 : les alertes de recherche d'un compte supprimé disparaissent. */
@Component
@RequiredArgsConstructor
class SearchAlertEraser implements AccountEraser {

    private final SearchAlertRepository alerts;

    @Override
    public void erase(UUID userId) {
        alerts.eraseOf(userId);
    }
}
