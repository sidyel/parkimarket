package sn.parkimarket.finance.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.finance.domain.Commission;
import sn.parkimarket.finance.domain.CommissionDirection;
import sn.parkimarket.finance.domain.CommissionStatus;

public interface CommissionRepository extends JpaRepository<Commission, UUID> {

    List<Commission> findByPaymentIdAndStatus(UUID paymentId, CommissionStatus status);

    List<Commission> findByTransactionId(UUID transactionId);

    @Query("""
            select coalesce(sum(c.amount), 0) from Commission c
            where c.ownerId = :owner and c.direction = :direction and c.status = :status
              and (:blocked = true and c.blockedAt is not null or :blocked = false and c.blockedAt is null)
            """)
    long total(
            @Param("owner") UUID owner,
            @Param("direction") CommissionDirection direction,
            @Param("status") CommissionStatus status,
            @Param("blocked") boolean blocked);
}
