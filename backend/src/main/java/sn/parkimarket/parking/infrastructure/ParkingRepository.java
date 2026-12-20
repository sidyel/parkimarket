package sn.parkimarket.parking.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingStatus;

public interface ParkingRepository extends JpaRepository<Parking, UUID> {

    List<Parking> findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(UUID ownerId);

    Optional<Parking> findByIdAndDeletedAtIsNull(UUID id);

    long countByOwnerIdAndStatusAndDeletedAtIsNull(UUID ownerId, ParkingStatus status);

    boolean existsBySlug(String slug);

    Optional<Parking> findBySlugAndDeletedAtIsNull(String slug);

    Page<Parking> findByRecheckRequestedAtIsNotNullAndDeletedAtIsNull(Pageable page);

    /** @param text motif {@code LIKE} en minuscules, caractère d'échappement {@code !} */
    @Query("""
            SELECT p FROM Parking p
            WHERE p.deletedAt IS NULL AND (:status IS NULL OR p.status = :status)
              AND (lower(p.name) LIKE :text ESCAPE '!' OR lower(p.ninea) LIKE :text ESCAPE '!'
                   OR lower(p.rccm) LIKE :text ESCAPE '!')
            """)
    Page<Parking> search(@Param("text") String text, @Param("status") ParkingStatus status, Pageable page);

    /** F-CLI-40 : les établissements validés d'une ville (toutes si elle n'est pas précisée). */
    @Query("""
            SELECT p FROM Parking p
            WHERE p.deletedAt IS NULL AND p.status = sn.parkimarket.parking.domain.ParkingStatus.VALIDE
              AND (:city IS NULL OR p.cityId = :city)
            ORDER BY p.name
            """)
    List<Parking> findOpen(@Param("city") UUID city, Pageable page);

    @org.springframework.data.jpa.repository.Query(
            value = "select count(*) from parkings where status = 'VALIDE' and deleted_at is null",
            nativeQuery = true)
    long countActive();

    /** F-CLI-13 : les établissements validés qui ont une position. */
    @Query("""
            SELECT p FROM Parking p
            WHERE p.deletedAt IS NULL AND p.status = sn.parkimarket.parking.domain.ParkingStatus.VALIDE
              AND p.latitude IS NOT NULL AND p.longitude IS NOT NULL
            ORDER BY p.name
            """)
    java.util.List<Parking> findOnMap(Pageable page);
}
