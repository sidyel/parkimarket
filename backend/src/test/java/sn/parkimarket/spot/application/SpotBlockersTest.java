package sn.parkimarket.spot.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import sn.parkimarket.spot.domain.SubscriptionStatus;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;
import sn.parkimarket.spot.infrastructure.SpotSubscriptionRepository;

/** F-CLI-06 : une place réservée ou un abonnement de place actif empêche la suppression ou la fermeture. */
class SpotBlockersTest {

    private static final UUID ID = UUID.randomUUID();

    private final SpotBookingRepository bookings = mock(SpotBookingRepository.class);
    private final SpotSubscriptionRepository subscriptions = mock(SpotSubscriptionRepository.class);
    private final SpotBlockers blocker = new SpotBlockers(bookings, subscriptions);

    @Test
    void nothingBlocksWithoutBookingNorSubscription() {
        assertThat(blocker.reasons(ID)).isEmpty();
        assertThat(blocker.parkingReasons(ID)).isEmpty();
    }

    @Test
    void anOpenBookingBlocks() {
        when(bookings.existsByClientIdAndStatusIn(eq(ID), any())).thenReturn(true);
        when(bookings.existsByParkingIdAndStatusIn(eq(ID), any())).thenReturn(true);

        assertThat(blocker.reasons(ID)).containsExactly("OPEN_SPOT");
        assertThat(blocker.parkingReasons(ID)).containsExactly("OPEN_SPOT");
    }

    @Test
    void anActiveMonthlySubscriptionBlocks() {
        when(subscriptions.existsByClientIdAndStatus(ID, SubscriptionStatus.ACTIVE))
                .thenReturn(true);
        when(subscriptions.existsByParkingIdAndStatus(ID, SubscriptionStatus.ACTIVE))
                .thenReturn(true);

        assertThat(blocker.reasons(ID)).containsExactly("OPEN_SPOT_SUBSCRIPTION");
        assertThat(blocker.parkingReasons(ID)).containsExactly("OPEN_SPOT_SUBSCRIPTION");
    }
}
