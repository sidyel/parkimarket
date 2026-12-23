package sn.parkimarket.finance.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.parking.application.ParkingBlocker;
import sn.parkimarket.user.application.AccountBlocker;

/**
 * F-CLI-06 : l'argent qui reste à reverser, à régler ou bloqué par un litige empêche de supprimer le compte d'un
 * établissement ou de fermer l'un de ses établissements (le solde est tenu par propriétaire).
 */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class BalanceBlocker implements AccountBlocker, ParkingBlocker {

    private final BalanceService balances;
    private final ParkingAccess parkings;

    @Override
    public List<String> reasons(UUID userId) {
        return of(userId);
    }

    @Override
    public List<String> parkingReasons(UUID parkingId) {
        return of(parkings.ownerOf(parkingId));
    }

    private List<String> of(UUID ownerId) {
        BalanceService.Balance balance = balances.of(ownerId);
        List<String> reasons = new ArrayList<>();
        if (balance.platformOwes() > 0 || balance.blocked() > 0) {
            reasons.add("MONEY_OWED_TO_YOU");
        }
        if (balance.ownerOwes() > 0) {
            reasons.add("MONEY_OWED_BY_YOU");
        }
        return reasons;
    }
}
