package sn.parkimarket.rental.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.rental.domain.DisputeStatus;
import sn.parkimarket.rental.domain.RentalDispute;

public interface RentalDisputeRepository extends JpaRepository<RentalDispute, UUID> {

    List<RentalDispute> findByReservationIdOrderByCreatedAt(UUID reservationId);

    Optional<RentalDispute> findByReservationIdAndStatus(UUID reservationId, DisputeStatus status);
}
