package sn.parkimarket.spot.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.spot.domain.ParkingSpot;

public interface ParkingSpotRepository extends JpaRepository<ParkingSpot, UUID> {

    List<ParkingSpot> findByParkingIdAndDeletedAtIsNullOrderByNumber(UUID parkingId);

    Optional<ParkingSpot> findByIdAndDeletedAtIsNull(UUID id);

    Optional<ParkingSpot> findByParkingIdAndNumberAndDeletedAtIsNull(UUID parkingId, String number);

    long countByZoneIdAndDeletedAtIsNull(UUID zoneId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.Query("select s from ParkingSpot s where s.id = :id")
    Optional<ParkingSpot> lockById(@org.springframework.data.repository.query.Param("id") UUID id);
}
