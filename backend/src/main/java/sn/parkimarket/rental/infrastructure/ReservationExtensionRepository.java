package sn.parkimarket.rental.infrastructure;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.rental.domain.ReservationExtension;

public interface ReservationExtensionRepository extends JpaRepository<ReservationExtension, UUID> {

    /** La demande en cours (DEMANDEE ou A_PAYER) de la réservation, verrouillée. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select e from ReservationExtension e
            where e.reservationId = :reservation
              and e.status in (sn.parkimarket.rental.domain.ExtensionStatus.DEMANDEE,
                               sn.parkimarket.rental.domain.ExtensionStatus.A_PAYER)
            """)
    Optional<ReservationExtension> lockOpen(@Param("reservation") UUID reservationId);

    @Query("""
            select e from ReservationExtension e
            where e.reservationId = :reservation
              and e.status in (sn.parkimarket.rental.domain.ExtensionStatus.DEMANDEE,
                               sn.parkimarket.rental.domain.ExtensionStatus.A_PAYER)
            """)
    Optional<ReservationExtension> findOpen(@Param("reservation") UUID reservationId);

    Optional<ReservationExtension> findFirstByReservationIdOrderByCreatedAtDesc(UUID reservationId);

    @Query("""
            select e from ReservationExtension e
            where e.status = sn.parkimarket.rental.domain.ExtensionStatus.DEMANDEE and e.answerBy <= :now
            order by e.answerBy
            """)
    List<ReservationExtension> dueForAnswer(@Param("now") Instant now, Pageable page);

    @Query("""
            select e from ReservationExtension e
            where e.status = sn.parkimarket.rental.domain.ExtensionStatus.A_PAYER and e.paymentExpiresAt <= :now
            order by e.paymentExpiresAt
            """)
    List<ReservationExtension> dueForPayment(@Param("now") Instant now, Pageable page);
}
