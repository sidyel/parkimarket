package sn.parkimarket.favorite.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.favorite.domain.Favorite;

public interface FavoriteRepository extends JpaRepository<Favorite, UUID> {

    void deleteByUserId(UUID userId);

    List<Favorite> findTop200ByUserIdOrderByCreatedAtDesc(UUID userId);

    boolean existsByUserIdAndListingId(UUID userId, UUID listingId);

    void deleteByUserIdAndListingId(UUID userId, UUID listingId);
}
