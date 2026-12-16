package sn.parkimarket.parking.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import sn.parkimarket.parking.domain.ParkingManager;

public interface ParkingManagerRepository extends JpaRepository<ParkingManager, UUID> {

    Optional<ParkingManager> findByParkingIdAndPhone(UUID parkingId, String phone);

    Optional<ParkingManager> findByIdAndParkingId(UUID id, UUID parkingId);

    List<ParkingManager> findByParkingIdAndActiveTrueOrderByCreatedAt(UUID parkingId);

    List<ParkingManager> findByPhoneAndUserIdIsNullAndActiveTrue(String phone);

    boolean existsByParkingIdAndUserIdAndActiveTrue(UUID parkingId, UUID userId);

    boolean existsByUserIdAndActiveTrue(UUID userId);

    List<ParkingManager> findByUserIdAndActiveTrue(UUID userId);

    @Query("select m from ParkingManager m where m.phone = :phone and m.parkingId in"
            + " (select p.id from Parking p where p.ownerId = :ownerId)")
    List<ParkingManager> findByPhoneAndOwner(String phone, UUID ownerId);

    @Query(
            value =
                    "select count(*) from parking_manager_invitation_sends where owner_id = :ownerId and sent_at > :since",
            nativeQuery = true)
    long countSends(UUID ownerId, Instant since);

    @Modifying
    @Query(
            value = "insert into parking_manager_invitation_sends (owner_id, sent_at) values (:ownerId, :sentAt)",
            nativeQuery = true)
    void recordSend(UUID ownerId, Instant sentAt);

    /** Deux invitations simultanées du même propriétaire passent l'une après l'autre : le plafond tient. */
    @Query(value = "select 1 from (select pg_advisory_xact_lock(hashtext(:key))) locked", nativeQuery = true)
    Integer lockKey(String key);
}
