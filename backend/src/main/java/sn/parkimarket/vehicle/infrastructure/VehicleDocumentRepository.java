package sn.parkimarket.vehicle.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.vehicle.domain.VehicleDocument;

public interface VehicleDocumentRepository extends JpaRepository<VehicleDocument, UUID> {

    List<VehicleDocument> findByVehicleIdAndDeletedAtIsNullOrderByCreatedAt(UUID vehicleId);

    long countByVehicleId(UUID vehicleId);
}
