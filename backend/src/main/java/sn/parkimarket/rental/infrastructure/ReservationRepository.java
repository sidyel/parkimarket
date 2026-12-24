package sn.parkimarket.rental.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;

public interface ReservationRepository
        extends JpaRepository<Reservation, UUID>,
                org.springframework.data.jpa.repository.JpaSpecificationExecutor<Reservation> {

    /** Comme {@link #blockingReferences}, avec les réservations entières (F-PRO-15). */
    @Query(value = """
            select r.* from reservations r
            where r.vehicle_id = :vehicle and r.status in (:statuses)
              and r.period && tstzrange(cast(:from as timestamptz), cast(:to as timestamptz))
            order by r.start_at
            """, nativeQuery = true)
    List<Reservation> blockingReservations(
            @Param("vehicle") UUID vehicle,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("statuses") Collection<String> statuses);

    /** Réservations d'un établissement qui touchent la période [from, to[ (F-PRO-30, F-PRO-60). */
    List<Reservation> findByParkingIdAndStatusInAndStartAtLessThanAndEndAtGreaterThanOrderByStartAt(
            UUID parkingId, Collection<ReservationStatus> statuses, Instant to, Instant from);

    /** Réservations d'un établissement qui commencent dans [from, to[ (F-PRO-65). */
    List<Reservation> findByParkingIdAndStatusInAndStartAtGreaterThanEqualAndStartAtLessThan(
            UUID parkingId, Collection<ReservationStatus> statuses, Instant from, Instant to);

    /** Locations en cours d'un établissement, même au-delà de leur fin prévue : le véhicule n'est pas rentré. */
    List<Reservation> findByParkingIdAndStatus(UUID parkingId, ReservationStatus status);

    List<Reservation> findTop50ByClientIdOrderByCreatedAtDesc(UUID clientId);

    boolean existsByVehicleIdAndStatus(UUID vehicleId, ReservationStatus status);

    boolean existsByClientIdAndStatusIn(UUID clientId, java.util.Collection<ReservationStatus> statuses);

    boolean existsByParkingIdAndStatusIn(UUID parkingId, java.util.Collection<ReservationStatus> statuses);

    List<Reservation> findByVehicleIdAndStatusInAndEndAtGreaterThanOrderByStartAt(
            UUID vehicleId, Collection<ReservationStatus> statuses, Instant after);

    boolean existsByClientIdAndParkingIdAndStatusIn(
            UUID clientId, UUID parkingId, java.util.Collection<ReservationStatus> statuses);

    List<Reservation> findTop100ByParkingIdOrderByStartAtDesc(UUID parkingId);

    List<Reservation> findTop100ByParkingIdAndStatusOrderByStartAtDesc(UUID parkingId, ReservationStatus status);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from Reservation r where r.id = :id")
    java.util.Optional<Reservation> lockById(@Param("id") UUID id);

    java.util.Optional<Reservation> findByQrToken(String qrToken);

    /** 8.4 : absences non contestées dont le délai de contestation est passé. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.NON_PRESENTE
              and r.noShowSettledAt is null and r.noShowContestedAt is null
              and r.noShowContestUntil <= :now
            order by r.noShowContestUntil
            """)
    List<Reservation> dueForNoShowSettlement(@Param("now") Instant now, org.springframework.data.domain.Pageable page);

    /** 9.6 : locations restées confirmées après leur fin prévue, sans alerte déjà créée. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.CONFIRMEE
              and r.unfinishedAlertedAt is null and r.endAt <= :cutoff
            order by r.endAt
            """)
    List<Reservation> dueForUnfinishedAlert(
            @Param("cutoff") Instant cutoff, org.springframework.data.domain.Pageable page);

    /** Réservations dont le délai de paiement est dépassé. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.EN_ATTENTE_PAIEMENT
              and r.paymentExpiresAt <= :now
            order by r.paymentExpiresAt
            """)
    List<Reservation> dueForPaymentExpiry(@Param("now") Instant now, org.springframework.data.domain.Pageable page);

    /** MKT-10 : achats confirmés, acceptés par le client pour la publicité et pas encore envoyés. */
    @Query("""
            select r from Reservation r
            where r.adsConsent = true and r.purchaseTrackedAt is null
              and r.status in (sn.parkimarket.rental.domain.ReservationStatus.CONFIRMEE,
                               sn.parkimarket.rental.domain.ReservationStatus.EN_COURS,
                               sn.parkimarket.rental.domain.ReservationStatus.TERMINEE)
            order by r.createdAt
            """)
    List<Reservation> untrackedPurchases(org.springframework.data.domain.Pageable page);

    /** 13.2 : locations confirmées qui commencent bientôt, sans rappel déjà envoyé. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.CONFIRMEE
              and r.startAt > :now and r.startAt <= :horizon and r.startRemindedAt is null
            order by r.startAt
            """)
    List<Reservation> dueForStartReminder(
            @Param("now") Instant now,
            @Param("horizon") Instant horizon,
            org.springframework.data.domain.Pageable page);

    /** 13.2 : locations en cours à rendre bientôt, sans rappel déjà envoyé. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.EN_COURS
              and r.endAt <= :horizon and r.endRemindedAt is null
            order by r.endAt
            """)
    List<Reservation> dueForReturnReminder(
            @Param("horizon") Instant horizon, org.springframework.data.domain.Pageable page);

    /** 8.7 : locations en cours dont la fin prévue est dépassée de plus que le délai de libération. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.EN_COURS and r.autoReleaseAt <= :now
            order by r.autoReleaseAt
            """)
    List<Reservation> dueForAutoRelease(@Param("now") Instant now, org.springframework.data.domain.Pageable page);

    /** 8.7 : longues locations remises avant l'heure limite de la première libération. */
    @Query("""
            select r from Reservation r
            where r.status = sn.parkimarket.rental.domain.ReservationStatus.EN_COURS
              and r.firstReleaseAt <= :now
            order by r.firstReleaseAt
            """)
    List<Reservation> dueForFirstRelease(@Param("now") Instant now, org.springframework.data.domain.Pageable page);

    /** 8.4, étape 5 : encaissements directs dont le délai de réponse du client est passé. */
    @Query("""
            select r from Reservation r
            where r.clientConfirmationDeadline <= :now
            order by r.clientConfirmationDeadline
            """)
    List<Reservation> dueForClientConfirmation(
            @Param("now") Instant now, org.springframework.data.domain.Pageable page);

    /** 8.5 : locations terminées dont l'encaissement est à contrôler. */
    @Query("""
            select r from Reservation r
            where r.uncollectedAlertAt <= :now
            order by r.uncollectedAlertAt
            """)
    List<Reservation> dueForCollectionCheck(@Param("now") Instant now, org.springframework.data.domain.Pageable page);

    /** RG-20 : annulations par l'établissement depuis une date. */
    @Query("""
            select count(r) from Reservation r
            where r.parkingId = :parking and r.cancelledBy = 'PARKING' and r.cancelledAt >= :since
            """)
    long countCancelledByParking(@Param("parking") UUID parking, @Param("since") Instant since);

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

    @org.springframework.data.jpa.repository.Query(
            value =
                    "select count(*) from reservations where created_at >= :from and created_at < :to and status not in ('EN_ATTENTE_PAIEMENT', 'EXPIREE', 'REFUSEE', 'ANNULEE_CLIENT', 'ANNULEE_PARKING')",
            nativeQuery = true)
    long countKept(
            @org.springframework.data.repository.query.Param("from") java.time.Instant from,
            @org.springframework.data.repository.query.Param("to") java.time.Instant to);
}
