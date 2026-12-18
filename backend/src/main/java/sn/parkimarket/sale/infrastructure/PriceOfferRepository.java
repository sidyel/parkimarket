package sn.parkimarket.sale.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.sale.domain.OfferStatus;
import sn.parkimarket.sale.domain.PriceOffer;

public interface PriceOfferRepository extends JpaRepository<PriceOffer, UUID> {

    boolean existsByListingIdIn(java.util.Collection<UUID> listingIds);

    List<PriceOffer> findTop100ByParkingIdOrderByCreatedAtDesc(UUID parkingId);

    List<PriceOffer> findTop100ByClientIdOrderByCreatedAtDesc(UUID clientId);

    Optional<PriceOffer> findFirstByClientIdAndListingIdAndStatusOrderByExpiresAtDesc(
            UUID clientId, UUID listingId, OfferStatus status);

    boolean existsByClientIdAndParkingId(UUID clientId, UUID parkingId);

    @Query("select o from PriceOffer o where o.status in (sn.parkimarket.sale.domain.OfferStatus.EN_ATTENTE,"
            + " sn.parkimarket.sale.domain.OfferStatus.CONTRE_OFFRE) and o.expiresAt <= :now order by o.expiresAt")
    List<PriceOffer> due(@Param("now") Instant now, Pageable page);
}
