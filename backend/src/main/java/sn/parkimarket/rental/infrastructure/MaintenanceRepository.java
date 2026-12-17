package sn.parkimarket.rental.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.rental.domain.MaintenancePeriod;

public interface MaintenanceRepository extends JpaRepository<MaintenancePeriod, UUID> {

    List<MaintenancePeriod> findByVehicleIdOrderByStartAt(UUID vehicleId);

    /** Maintenances de ces véhicules qui touchent la période [from, to[ (F-PRO-30, F-PRO-60). */
    List<MaintenancePeriod> findByVehicleIdInAndStartAtLessThanAndEndAtGreaterThanOrderByStartAt(
            java.util.Collection<UUID> vehicleIds, Instant to, Instant from);

    @Query(value = """
            select exists (
                select 1 from maintenance_periods m
                where m.vehicle_id = :vehicle
                  and m.period && tstzrange(cast(:from as timestamptz), cast(:to as timestamptz)))
            """, nativeQuery = true)
    boolean overlaps(@Param("vehicle") UUID vehicle, @Param("from") Instant from, @Param("to") Instant to);
}
