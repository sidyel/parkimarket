package sn.parkimarket.rental.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.rental.domain.Inspection;
import sn.parkimarket.rental.domain.InspectionType;

public interface InspectionRepository extends JpaRepository<Inspection, UUID> {

    List<Inspection> findByReservationIdOrderByPerformedAt(UUID reservationId);

    Optional<Inspection> findByReservationIdAndType(UUID reservationId, InspectionType type);
}
