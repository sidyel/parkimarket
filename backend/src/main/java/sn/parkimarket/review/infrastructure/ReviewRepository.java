package sn.parkimarket.review.infrastructure;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.review.domain.Review;

public interface ReviewRepository extends JpaRepository<Review, UUID> {

    Optional<Review> findByAuthorIdAndTransactionTypeAndTransactionId(
            UUID authorId, String transactionType, UUID transactionId);

    List<Review> findByAuthorIdOrderByCreatedAtDesc(UUID authorId);

    List<Review> findByParkingIdAndHiddenFalseOrderByCreatedAtDesc(UUID parkingId, Pageable page);

    List<Review> findByParkingIdOrderByCreatedAtDesc(UUID parkingId, Pageable page);

    List<Review> findByHiddenOrderByCreatedAtDesc(boolean hidden, Pageable page);

    List<Review> findByListingIdAndHiddenFalseOrderByCreatedAtDesc(UUID listingId, Pageable page);

    /** RG-41 : la note d'un parking est la moyenne de ses avis visibles. */
    @Query(
            "select count(r), coalesce(avg(r.rating), 0) from Review r where r.parkingId = :parking and r.hidden = false")
    List<Object[]> summary(@Param("parking") UUID parking);

    @Query(
            "select count(r), coalesce(avg(r.rating), 0) from Review r where r.listingId = :listing and r.hidden = false")
    List<Object[]> listingSummary(@Param("listing") UUID listing);
}
