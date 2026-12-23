package sn.parkimarket.sale.infrastructure;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.sale.domain.PurchaseHold;
import sn.parkimarket.sale.domain.PurchaseStatus;

public interface PurchaseHoldRepository extends JpaRepository<PurchaseHold, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select h from PurchaseHold h where h.id = :id")
    Optional<PurchaseHold> lockById(@Param("id") UUID id);

    List<PurchaseHold> findTop100ByParkingIdOrderByCreatedAtDesc(UUID parkingId);

    List<PurchaseHold> findTop100ByClientIdOrderByCreatedAtDesc(UUID clientId);

    boolean existsByClientIdAndStatusIn(UUID clientId, List<PurchaseStatus> statuses);

    boolean existsByParkingIdAndStatusIn(UUID parkingId, List<PurchaseStatus> statuses);

    boolean existsByVehicleIdAndStatusIn(UUID vehicleId, List<PurchaseStatus> statuses);

    boolean existsByClientIdAndParkingIdAndStatusIn(UUID clientId, UUID parkingId, List<PurchaseStatus> statuses);

    Optional<PurchaseHold> findFirstByVehicleIdAndStatusIn(UUID vehicleId, List<PurchaseStatus> statuses);

    @Query("select h from PurchaseHold h where h.status = sn.parkimarket.sale.domain.PurchaseStatus.BLOQUEE"
            + " and h.expiresAt <= :now order by h.expiresAt")
    List<PurchaseHold> expired(@Param("now") Instant now, Pageable page);

    @Query("select h from PurchaseHold h where h.status = sn.parkimarket.sale.domain.PurchaseStatus.BLOQUEE"
            + " and h.remindedAt is null and h.expiresAt <= :before and h.expiresAt > :now order by h.expiresAt")
    List<PurchaseHold> remindable(@Param("now") Instant now, @Param("before") Instant before, Pageable page);

    @Query("select h from PurchaseHold h where h.status = sn.parkimarket.sale.domain.PurchaseStatus.ACOMPTE_EN_ATTENTE"
            + " and h.paymentExpiresAt <= :now")
    List<PurchaseHold> paymentExpired(@Param("now") Instant now, Pageable page);

    @Query("select h from PurchaseHold h where h.status = sn.parkimarket.sale.domain.PurchaseStatus.CONCLUE"
            + " and h.fundsReleasedAt is null and h.disputedAt is null and h.releaseAt <= :now")
    List<PurchaseHold> releasable(@Param("now") Instant now, Pageable page);

    @Query("select h from PurchaseHold h where h.status = sn.parkimarket.sale.domain.PurchaseStatus.ANNULEE"
            + " and h.depositOutcome = 'EN_ATTENTE' and h.contestUntil <= :now")
    List<PurchaseHold> contestElapsed(@Param("now") Instant now, Pageable page);

    @Query("select h from PurchaseHold h where h.status = sn.parkimarket.sale.domain.PurchaseStatus.CONCLUE"
            + " and h.clientConfirmationDeadline <= :now")
    List<PurchaseHold> confirmationDue(@Param("now") Instant now, Pageable page);
}
