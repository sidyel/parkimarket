package sn.parkimarket.spot.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.spot.domain.ParkingZone;

public interface ParkingZoneRepository extends JpaRepository<ParkingZone, UUID> {

    List<ParkingZone> findByParkingIdAndDeletedAtIsNullOrderByName(UUID parkingId);

    Optional<ParkingZone> findByParkingIdAndNameAndDeletedAtIsNull(UUID parkingId, String name);

    Optional<ParkingZone> findByIdAndDeletedAtIsNull(UUID id);
}
