package sn.parkimarket.spot.application;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.parking.application.ParkingBlocker;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.domain.SubscriptionStatus;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;
import sn.parkimarket.spot.infrastructure.SpotSubscriptionRepository;
import sn.parkimarket.user.application.AccountBlocker;

/** F-CLI-06 : une place réservée ou un abonnement de place actif empêche de supprimer le compte ou de fermer l'établissement. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class SpotBlockers implements AccountBlocker, ParkingBlocker {

    private static final List<SpotBookingStatus> OPEN = Arrays.stream(SpotBookingStatus.values())
            .filter(SpotBookingStatus::blocks)
            .toList();

    private final SpotBookingRepository bookings;
    private final SpotSubscriptionRepository subscriptions;

    @Override
    public List<String> reasons(UUID userId) {
        List<String> reasons = new ArrayList<>();
        if (bookings.existsByClientIdAndStatusIn(userId, OPEN)) {
            reasons.add("OPEN_SPOT");
        }
        if (subscriptions.existsByClientIdAndStatus(userId, SubscriptionStatus.ACTIVE)) {
            reasons.add("OPEN_SPOT_SUBSCRIPTION");
        }
        return reasons;
    }

    @Override
    public List<String> parkingReasons(UUID parkingId) {
        List<String> reasons = new ArrayList<>();
        if (bookings.existsByParkingIdAndStatusIn(parkingId, OPEN)) {
            reasons.add("OPEN_SPOT");
        }
        if (subscriptions.existsByParkingIdAndStatus(parkingId, SubscriptionStatus.ACTIVE)) {
            reasons.add("OPEN_SPOT_SUBSCRIPTION");
        }
        return reasons;
    }
}
