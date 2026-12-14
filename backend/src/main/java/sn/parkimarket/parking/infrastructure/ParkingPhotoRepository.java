package sn.parkimarket.parking.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.parking.domain.ParkingPhoto;

public interface ParkingPhotoRepository extends JpaRepository<ParkingPhoto, UUID> {

    List<ParkingPhoto> findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(UUID parkingId);
}
