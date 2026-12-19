package sn.parkimarket.rental.infrastructure;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import sn.parkimarket.rental.domain.ReturnFee;

public interface ReturnFeeRepository extends JpaRepository<ReturnFee, UUID> {

    Optional<ReturnFee> findByReservationId(UUID reservationId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select f from ReturnFee f where f.id = :id")
    Optional<ReturnFee> lockById(UUID id);
}
