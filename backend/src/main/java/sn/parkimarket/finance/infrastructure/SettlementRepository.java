package sn.parkimarket.finance.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.finance.domain.Settlement;

public interface SettlementRepository extends JpaRepository<Settlement, UUID> {

    List<Settlement> findByOwnerIdOrderByCreatedAtDesc(UUID ownerId);

    boolean existsByReversesSettlementId(UUID settlementId);

    @Query(value = "select cast(pg_advisory_xact_lock(hashtextextended(:key, 0)) as text)", nativeQuery = true)
    String lockKey(@Param("key") String key);
}
