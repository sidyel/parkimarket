package sn.parkimarket.rental.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.rental.domain.Reservation;

public interface ReservationRepository extends JpaRepository<Reservation, UUID> {

    @Query(value = "select nextval('reservation_number_seq')", nativeQuery = true)
    long nextNumber();

    /** Références des réservations qui bloquent le calendrier du véhicule sur cette période (RG-10, RG-11). */
    @Query(value = """
            select r.reference from reservations r
            where r.vehicle_id = :vehicle and r.status in (:statuses)
              and r.period && tstzrange(cast(:from as timestamptz), cast(:to as timestamptz))
            order by r.start_at
            """, nativeQuery = true)
    List<String> blockingReferences(
            @Param("vehicle") UUID vehicle,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("statuses") Collection<String> statuses);
}
