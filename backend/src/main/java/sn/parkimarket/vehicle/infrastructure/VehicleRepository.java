package sn.parkimarket.vehicle.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehicleStatus;

public interface VehicleRepository extends JpaRepository<Vehicle, UUID> {

    /** Verrou d'écriture sur la ligne du véhicule : sérialise les écritures de son calendrier (RG-10). */
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Vehicle v where v.id = :id and v.deletedAt is null")
    Optional<Vehicle> lockById(@Param("id") UUID id);

    List<Vehicle> findByParkingIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID parkingId);

    Optional<Vehicle> findByIdAndDeletedAtIsNull(UUID id);

    /** RG-03 : la plaque est-elle prise par un autre véhicule ni supprimé ni vendu ? */
    @Query("""
            SELECT count(v) > 0 FROM Vehicle v
            WHERE v.deletedAt IS NULL AND v.status <> :sold AND v.plateNumber = :plate
              AND (:self IS NULL OR v.id <> :self)
            """)
    boolean plateTaken(@Param("plate") String plate, @Param("self") UUID self, @Param("sold") VehicleStatus sold);

    @Query("""
            SELECT count(v) > 0 FROM Vehicle v
            WHERE v.deletedAt IS NULL AND v.status <> :sold AND v.vin = :vin
              AND (:self IS NULL OR v.id <> :self)
            """)
    boolean vinTaken(@Param("vin") String vin, @Param("self") UUID self, @Param("sold") VehicleStatus sold);

    /** Modèles saisis librement, en attente de l'administrateur. */
    Page<Vehicle> findByModelIdIsNullAndDeletedAtIsNull(Pageable page);

    @Query("""
            SELECT v FROM Vehicle v
            WHERE v.deletedAt IS NULL AND EXISTS (SELECT 1 FROM VehicleDocument d
                  WHERE d.vehicleId = v.id AND d.deletedAt IS NULL AND d.status = 'EN_ATTENTE')
            """)
    Page<Vehicle> withPendingDocuments(Pageable page);
}
