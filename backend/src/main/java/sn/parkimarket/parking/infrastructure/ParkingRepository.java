package sn.parkimarket.parking.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingStatus;

public interface ParkingRepository extends JpaRepository<Parking, UUID> {

    List<Parking> findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID ownerId);

    Optional<Parking> findByIdAndDeletedAtIsNull(UUID id);

    long countByOwnerIdAndStatusAndDeletedAtIsNull(UUID ownerId, ParkingStatus status);

    boolean existsBySlug(String slug);
}
