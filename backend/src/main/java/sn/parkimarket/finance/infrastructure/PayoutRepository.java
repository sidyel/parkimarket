package sn.parkimarket.finance.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.finance.domain.Payout;
import sn.parkimarket.finance.domain.PayoutStatus;

public interface PayoutRepository extends JpaRepository<Payout, UUID> {

    @Query("select coalesce(sum(p.amount), 0) from Payout p where p.transactionId = :tx")
    long totalFor(@Param("tx") UUID transactionId);

    @Query("select coalesce(sum(p.amount), 0) from Payout p where p.ownerId = :owner and p.status = :status")
    long total(@Param("owner") UUID owner, @Param("status") PayoutStatus status);

    List<Payout> findByOwnerIdAndStatus(UUID ownerId, PayoutStatus status);

    List<Payout> findBySettlementId(UUID settlementId);

    List<Payout> findByTransactionIdInAndStatus(java.util.Collection<UUID> transactionIds, PayoutStatus status);

    @Query("select min(p.releasedAt) from Payout p where p.ownerId = :owner and p.status = 'A_REVERSER'")
    java.time.Instant oldestOpen(@Param("owner") UUID owner);

    @Query("select distinct p.ownerId from Payout p where p.status = 'A_REVERSER'")
    List<UUID> ownersWithOpenPayouts();
}
