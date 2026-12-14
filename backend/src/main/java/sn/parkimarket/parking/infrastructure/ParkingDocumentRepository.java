package sn.parkimarket.parking.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.parking.domain.ParkingDocument;

public interface ParkingDocumentRepository extends JpaRepository<ParkingDocument, UUID> {

    List<ParkingDocument> findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(UUID parkingId);

    long countByParkingId(UUID parkingId);
}
