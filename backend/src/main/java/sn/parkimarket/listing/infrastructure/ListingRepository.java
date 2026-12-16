package sn.parkimarket.listing.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingStatus;

public interface ListingRepository extends JpaRepository<Listing, UUID> {

    Optional<Listing> findByIdAndDeletedAtIsNull(UUID id);

    List<Listing> findByVehicleIdAndStatusNot(UUID vehicleId, ListingStatus status);

    List<Listing> findByParkingIdAndStatusNotOrderByCreatedAtDesc(UUID parkingId, ListingStatus status);

    boolean existsByShortCode(String shortCode);

    Optional<Listing> findByShortCode(String shortCode);

    Page<Listing> findByStatus(ListingStatus status, Pageable page);

    @Query("SELECT l FROM Listing l WHERE l.status = 'PUBLIEE' AND (l.pendingText = true OR l.pendingPhotos = true)")
    Page<Listing> withPendingChange(Pageable page);

    /** RG-04 : la vue {@code visible_listings} est la seule définition de la visibilité. */
    @Query(value = "SELECT count(*) > 0 FROM visible_listings WHERE id = :id", nativeQuery = true)
    boolean isVisible(@Param("id") UUID id);

    Optional<Listing> findByShortCodeAndDeletedAtIsNull(String shortCode);

    @org.springframework.data.jpa.repository.Query(
            value = "select count(*) from listings where status = 'PUBLIEE' and deleted_at is null",
            nativeQuery = true)
    long countPublished();
}
