package sn.parkimarket.spot.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import sn.parkimarket.spot.domain.SpotSubscription;

public interface SpotSubscriptionRepository extends JpaRepository<SpotSubscription, UUID> {

    @Query("select s from SpotSubscription s where s.status = sn.parkimarket.spot.domain.SubscriptionStatus.ACTIVE")
    List<SpotSubscription> active(Pageable page);

    List<SpotSubscription> findByClientIdOrderByCreatedAtDesc(UUID clientId);

    boolean existsByClientIdAndStatus(UUID clientId, sn.parkimarket.spot.domain.SubscriptionStatus status);

    boolean existsByParkingIdAndStatus(UUID parkingId, sn.parkimarket.spot.domain.SubscriptionStatus status);
}
