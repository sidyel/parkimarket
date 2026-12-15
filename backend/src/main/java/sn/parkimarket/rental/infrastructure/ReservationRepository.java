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

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id")
    java.util.Optional<Reservation> lockById(@Param("id") UUID id);

    /** Réservations dont le délai de paiement est dépassé. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.EN_ATTENTE_PAIEMENT
              and r.paymentExpiresAt <= :now
            order by r.paymentExpiresAt
            """)
    List<Reservation> dueForPaymentExpiry(@Param("now") Instant now, org.springframework.data.domain.Pageable page);

    /** RG-18 : réservations dont l'établissement n'a pas répondu à temps. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.EN_ATTENTE_CONFIRMATION
              and r.confirmationDeadline <= :now
            order by r.confirmationDeadline
            """)
    List<Reservation> dueForConfirmation(@Param("now") Instant now, org.springframework.data.domain.Pageable page);

    /** Réservations en attente de paiement dont le délai court encore. */
    @Query("""
            select count(r) from Reservation r
            where r.clientId = :client
              and r.status = sn.parkimarket.rental.domain.ReservationStatus.EN_ATTENTE_PAIEMENT
              and r.paymentExpiresAt > :now
            """)
    long countAwaitingPayment(@Param("client") UUID client, @Param("now") Instant now);

    /** Verrou jusqu'à la fin de la transaction : deux réservations simultanées d'un client se comptent à la file. */
    @Query(value = "select cast(pg_advisory_xact_lock(hashtextextended(:key, 0)) as text)", nativeQuery = true)
    String lockKey(@Param("key") String key);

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
