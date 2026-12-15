package sn.parkimarket.finance.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.finance.domain.CommissionRate;
import sn.parkimarket.finance.domain.CommissionType;

public interface CommissionRateRepository extends JpaRepository<CommissionRate, UUID> {

    @Query("""
            select r from CommissionRate r
            where r.transactionType = :type and r.parkingId = :parkingId
              and r.validFrom <= :at and (r.validTo is null or r.validTo > :at)
            """)
    Optional<CommissionRate> activeFor(
            @Param("type") CommissionType type, @Param("parkingId") UUID parkingId, @Param("at") Instant at);

    @Query("""
            select r from CommissionRate r
            where r.transactionType = :type and r.parkingId is null
              and r.validFrom <= :at and (r.validTo is null or r.validTo > :at)
            """)
    Optional<CommissionRate> activeDefault(@Param("type") CommissionType type, @Param("at") Instant at);

    @Query("""
            select r from CommissionRate r
            where r.transactionType = :type and r.parkingId = :parkingId order by r.validFrom
            """)
    List<CommissionRate> chainFor(@Param("type") CommissionType type, @Param("parkingId") UUID parkingId);

    @Query("""
            select r from CommissionRate r
            where r.transactionType = :type and r.parkingId is null order by r.validFrom
            """)
    List<CommissionRate> defaultChain(@Param("type") CommissionType type);

    List<CommissionRate> findAllByOrderByTransactionTypeAscValidFromDesc();
}
