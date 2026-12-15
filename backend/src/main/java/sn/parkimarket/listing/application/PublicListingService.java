package sn.parkimarket.listing.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.listing.application.ListingViews.View;
import sn.parkimarket.listing.infrastructure.ListingRepository;

/** Consultation publique : seules les annonces visibles existent (RG-04). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicListingService {

    private final ListingRepository listings;
    private final ListingViews views;

    public View visible(UUID id) {
        return listings.findByIdAndDeletedAtIsNull(id)
                .filter(listing -> listings.isVisible(listing.getId()))
                .map(views::of)
                .orElseThrow(ListingErrors::notFound);
    }
}
