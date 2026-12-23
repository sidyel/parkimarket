package sn.parkimarket.rental.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.rental.domain.DisputeStatus;
import sn.parkimarket.rental.domain.RentalDispute;

public interface RentalDisputeRepository extends JpaRepository<RentalDispute, UUID> {

    List<RentalDispute> findByReservationIdOrderByCreatedAt(UUID reservationId);

    @org.springframework.data.jpa.repository.Query("""
            select count(d) > 0 from RentalDispute d, Reservation r
            where d.reservationId = r.id and d.status = 'OUVERT' and r.clientId = :client
            """)
    boolean openForClient(@org.springframework.data.repository.query.Param("client") UUID client);

    @org.springframework.data.jpa.repository.Query("""
            select count(d) > 0 from RentalDispute d, Reservation r
            where d.reservationId = r.id and d.status = 'OUVERT' and r.parkingId = :parking
            """)
    boolean openForParking(@org.springframework.data.repository.query.Param("parking") UUID parking);

    Optional<RentalDispute> findByReservationIdAndStatus(UUID reservationId, DisputeStatus status);
}
