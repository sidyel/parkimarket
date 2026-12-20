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

    List<Commission> findBySettlementId(UUID settlementId);

    /** Commissions espèces dues depuis avant `cutoff`, non contestées et pas encore relancées. */
    @Query("""
            select c from Commission c
            where c.direction = 'DUE_PAR_PROPRIETAIRE' and c.status = 'A_REGLER' and c.blockedAt is null
              and c.remindedAt is null and c.createdAt <= :cutoff and c.amount > 0
            order by c.createdAt
            """)
    List<Commission> dueForReminder(
            @Param("cutoff") java.time.Instant cutoff, org.springframework.data.domain.Pageable page);

    /** Commissions dues par un propriétaire et réclamables : non réglées, non contestées. */
    @Query("""
            select c from Commission c
            where c.ownerId = :owner and c.direction = 'DUE_PAR_PROPRIETAIRE'
              and c.status = 'A_REGLER' and c.blockedAt is null
            order by c.createdAt
            """)
    List<Commission> openDue(@Param("owner") UUID owner);

    @Query(
            "select coalesce(sum(c.amount), 0) from Commission c where c.transactionId = :tx and c.direction = 'RETENUE'")
    long totalRetained(@Param("tx") UUID transactionId);

    @Query("""
            select min(c.createdAt) from Commission c
            where c.ownerId = :owner and c.direction = 'DUE_PAR_PROPRIETAIRE' and c.status = 'A_REGLER'
            """)
    java.time.Instant oldestDue(@Param("owner") UUID owner);

    @Query("""
            select distinct c.ownerId from Commission c
            where c.direction = 'DUE_PAR_PROPRIETAIRE' and c.status = 'A_REGLER'
            """)
    List<UUID> ownersWithOpenCommissions();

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

    /** F-ADM-35 : ce qu'un établissement doit en commissions réclamables (les crédits viennent en déduction). */
    @Query("""
            select coalesce(sum(c.amount), 0) from Commission c
            where c.parkingId = :parking and c.direction = 'DUE_PAR_PROPRIETAIRE'
              and c.status = 'A_REGLER' and c.blockedAt is null
            """)
    long dueForParking(@Param("parking") UUID parkingId);

    /** F-ADM-35 : la plus ancienne commission réclamable d'un établissement. */
    @Query("""
            select min(c.createdAt) from Commission c
            where c.parkingId = :parking and c.direction = 'DUE_PAR_PROPRIETAIRE'
              and c.status = 'A_REGLER' and c.blockedAt is null and c.amount > 0
            """)
    java.time.Instant oldestDueForParking(@Param("parking") UUID parkingId);

    @Query("""
            select distinct c.parkingId from Commission c
            where c.direction = 'DUE_PAR_PROPRIETAIRE' and c.status = 'A_REGLER'
            """)
    List<UUID> parkingsWithOpenCommissions();

    @org.springframework.data.jpa.repository.Query(
            value =
                    "select coalesce(sum(amount), 0) from commissions where status <> 'ANNULEE' and blocked_at is null and created_at >= :from and created_at < :to",
            nativeQuery = true)
    long sumEarned(
            @org.springframework.data.repository.query.Param("from") java.time.Instant from,
            @org.springframework.data.repository.query.Param("to") java.time.Instant to);

    @org.springframework.data.jpa.repository.Query(
            value =
                    "select coalesce(sum(amount), 0) from commissions where status = 'A_REGLER' and blocked_at is null and direction = 'DUE_PAR_PROPRIETAIRE'",
            nativeQuery = true)
    long sumUnsettledCash();
}
