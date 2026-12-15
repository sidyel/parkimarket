package sn.parkimarket.vehicle.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.vehicle.domain.VehiclePhoto;

public interface VehiclePhotoRepository extends JpaRepository<VehiclePhoto, UUID> {

    List<VehiclePhoto> findByVehicleIdAndDeletedAtIsNullOrderByPositionAscCreatedAtAsc(UUID vehicleId);
}
