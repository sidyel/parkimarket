package sn.parkimarket.vehicle.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.vehicle.domain.VehicleDocument;

public interface VehicleDocumentRepository extends JpaRepository<VehicleDocument, UUID> {

    List<VehicleDocument> findByVehicleIdAndDeletedAtIsNullOrderByCreatedAt(UUID vehicleId);

    long countByVehicleId(UUID vehicleId);

    /** F-PRO-13 : pièces actuelles qui expirent avant {@code limit} et dont l'expiration n'a pas encore été signalée. */
    @org.springframework.data.jpa.repository.Query("""
            select d from VehicleDocument d
            where d.deletedAt is null and d.expiresAt is not null and d.expiresAt <= :limit
              and d.expiredAlertAt is null and d.status <> sn.parkimarket.vehicle.domain.VehicleDocumentStatus.REFUSE
            order by d.expiresAt
            """)
    List<VehicleDocument> expiringBefore(
            @org.springframework.data.repository.query.Param("limit") java.time.LocalDate limit,
            org.springframework.data.domain.Pageable page);
}
