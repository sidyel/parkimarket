package sn.parkimarket.sale.application;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.parking.application.ParkingBlocker;
import sn.parkimarket.sale.domain.PurchaseStatus;
import sn.parkimarket.sale.infrastructure.PurchaseHoldRepository;
import sn.parkimarket.user.application.AccountBlocker;

/** F-CLI-06 : un véhicule tenu pour un achat empêche de supprimer le compte ou de fermer l'établissement. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class PurchaseBlockers implements AccountBlocker, ParkingBlocker {

    private static final List<PurchaseStatus> OPEN =
            Arrays.stream(PurchaseStatus.values()).filter(PurchaseStatus::holds).toList();

    private final PurchaseHoldRepository holds;

    @Override
    public List<String> reasons(UUID userId) {
        List<String> reasons = new ArrayList<>();
        if (holds.existsByClientIdAndStatusIn(userId, OPEN)) {
            reasons.add("OPEN_PURCHASE");
        }
        return reasons;
    }

    @Override
    public List<String> parkingReasons(UUID parkingId) {
        List<String> reasons = new ArrayList<>();
        if (holds.existsByParkingIdAndStatusIn(parkingId, OPEN)) {
            reasons.add("OPEN_PURCHASE");
        }
        return reasons;
    }
}
