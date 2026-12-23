package sn.parkimarket.spot.infrastructure;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.spot.domain.SpotBooking;

public interface SpotBookingRepository extends JpaRepository<SpotBooking, UUID> {

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from SpotBooking b where b.id = :id")
    Optional<SpotBooking> lockById(@Param("id") UUID id);

    Optional<SpotBooking> findByQrToken(String qrToken);

    List<SpotBooking> findTop50ByClientIdOrderByCreatedAtDesc(UUID clientId);

    boolean existsByClientIdAndStatusIn(
            UUID clientId, java.util.Collection<sn.parkimarket.spot.domain.SpotBookingStatus> statuses);

    boolean existsByParkingIdAndStatusIn(
            UUID parkingId, java.util.Collection<sn.parkimarket.spot.domain.SpotBookingStatus> statuses);

    List<SpotBooking> findTop100ByParkingIdOrderByStartAtDesc(UUID parkingId);

    @Query(value = "select nextval('spot_booking_number_seq')", nativeQuery = true)
    long nextNumber();

    /** Verrou jusqu'à la fin de la transaction : deux demandes simultanées se comptent à la file. */
    @Query(value = "select cast(pg_advisory_xact_lock(hashtextextended(:key, 0)) as text)", nativeQuery = true)
    String lockKey(@Param("key") String key);

    /** Références des réservations qui occupent la place sur cette période (RG-10). */
    @Query(value = """
            select b.reference from spot_bookings b
            where b.spot_id = :spot and b.status in (:statuses)
              and b.period && tstzrange(cast(:from as timestamptz), cast(:to as timestamptz))
            order by b.start_at
            """, nativeQuery = true)
    List<String> blockingReferences(
            @Param("spot") UUID spot,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("statuses") Collection<String> statuses);

    @Query("""
            select count(b) from SpotBooking b
            where b.clientId = :client
              and b.status = sn.parkimarket.spot.domain.SpotBookingStatus.EN_ATTENTE_PAIEMENT
              and b.paymentExpiresAt > :now and b.subscriptionId is null
            """)
    long countAwaitingPayment(@Param("client") UUID client, @Param("now") Instant now);

    /** Réservations dont le délai de paiement est dépassé. */
    @Query("""
            select b from SpotBooking b
            where b.status = sn.parkimarket.spot.domain.SpotBookingStatus.EN_ATTENTE_PAIEMENT
              and b.paymentExpiresAt <= :now
            order by b.paymentExpiresAt
            """)
    List<SpotBooking> expired(@Param("now") Instant now, Pageable page);

    /** 8.5 : places terminées dont l'encaissement est à contrôler. */
    @Query("""
            select b from SpotBooking b
            where b.uncollectedAlertAt <= :now
            order by b.uncollectedAlertAt
            """)
    List<SpotBooking> dueForCollectionCheck(@Param("now") Instant now, Pageable page);

    /** Période finie sans entrée. */
    @Query("""
            select b from SpotBooking b
            where b.status = sn.parkimarket.spot.domain.SpotBookingStatus.CONFIRMEE and b.endAt <= :now
            order by b.endAt
            """)
    List<SpotBooking> endedUnused(@Param("now") Instant now, Pageable page);

    /** Période finie, argent en ligne à libérer à l'établissement (8.7). */
    @Query("""
            select b from SpotBooking b
            where b.status in (sn.parkimarket.spot.domain.SpotBookingStatus.TERMINEE,
                               sn.parkimarket.spot.domain.SpotBookingStatus.EN_COURS)
              and b.endAt <= :now and b.onlineAmount > 0
            order by b.endAt
            """)
    List<SpotBooking> dueForRelease(@Param("now") Instant now, Pageable page);

    List<SpotBooking> findBySubscriptionIdOrderByEndAtDesc(UUID subscriptionId);

    /** Réservations d'un client pour cette place, de la fin la plus lointaine (abonnement). */
    @Query("""
            select b from SpotBooking b
            where b.subscriptionId = :subscription
              and b.status in (sn.parkimarket.spot.domain.SpotBookingStatus.EN_ATTENTE_PAIEMENT,
                               sn.parkimarket.spot.domain.SpotBookingStatus.CONFIRMEE,
                               sn.parkimarket.spot.domain.SpotBookingStatus.EN_COURS,
                               sn.parkimarket.spot.domain.SpotBookingStatus.TERMINEE)
            order by b.endAt desc
            """)
    List<SpotBooking> latestOf(@Param("subscription") UUID subscription, Pageable page);

    /** Réservations qui occupent maintenant ou plus tard : le plan d'occupation (F-PRO-52). */
    @Query("""
            select b from SpotBooking b
            where b.parkingId = :parking
              and b.status in (sn.parkimarket.spot.domain.SpotBookingStatus.CONFIRMEE,
                               sn.parkimarket.spot.domain.SpotBookingStatus.EN_COURS,
                               sn.parkimarket.spot.domain.SpotBookingStatus.EN_ATTENTE_PAIEMENT)
              and b.startAt <= :now and b.endAt > :now
            """)
    List<SpotBooking> activeNow(@Param("parking") UUID parking, @Param("now") Instant now);

    /** Une réservation encore en cours après sa fin (dépassement) occupe toujours la place. */
    @Query("""
            select b from SpotBooking b
            where b.parkingId = :parking and b.status = sn.parkimarket.spot.domain.SpotBookingStatus.EN_COURS
              and b.endAt <= :now
            """)
    List<SpotBooking> overstaying(@Param("parking") UUID parking, @Param("now") Instant now);

    /** Les plaques d'un établissement : saisie de l'immatriculation à l'entrée et à la sortie (F-PRO-53). */
    @Query("""
            select b from SpotBooking b
            where b.parkingId = :parking and upper(b.plateNumber) = upper(:plate)
              and b.status in (sn.parkimarket.spot.domain.SpotBookingStatus.CONFIRMEE,
                               sn.parkimarket.spot.domain.SpotBookingStatus.EN_COURS)
            order by b.startAt
            """)
    List<SpotBooking> openByPlate(@Param("parking") UUID parking, @Param("plate") String plate);
}
