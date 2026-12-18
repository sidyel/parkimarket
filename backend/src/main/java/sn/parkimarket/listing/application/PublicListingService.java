package sn.parkimarket.listing.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.listing.application.ListingViews.View;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.parking.application.PublicParkingService;

/** Consultation publique : seules les annonces visibles existent (RG-04). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicListingService {

    private final ListingRepository listings;
    private final ListingViews views;
    private final PublicParkingService parkings;
    private final RentalPolicyService policies;
    private final ReferentialService referentials;

    public record Fiche(
            View view,
            PublicParkingService.Page parking,
            RentalPolicyService.Terms conditions,
            String categoryName,
            String categorySlug,
            List<String> equipments) {}

    /** Annonce citée par un message (F-CLI-52) : son établissement et son titre. */
    public record Context(UUID id, UUID parkingId, String title) {}

    /** Annonce visible : on peut écrire à l'établissement à son sujet. */
    public Context visibleContext(UUID id) {
        Listing listing = listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound);
        if (!listings.isVisible(id)) {
            throw ListingErrors.notFound();
        }
        return new Context(id, listing.getParkingId(), listing.getTitle());
    }

    public Context context(UUID id) {
        Listing listing = listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound);
        return new Context(id, listing.getParkingId(), listing.getTitle());
    }

    /** Annonce de vente visible : ce qu'il faut pour un essai, une offre ou un blocage (F-CLI-31 à F-CLI-33). */
    public record SaleContext(
            UUID id,
            UUID parkingId,
            UUID vehicleId,
            String title,
            long price,
            boolean negotiable,
            Long depositAmount) {}

    public SaleContext saleOf(UUID id) {
        Listing listing = listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound);
        if (!listings.isVisible(id)) {
            throw ListingErrors.notFound();
        }
        var terms = views.of(listing).sale();
        if (terms == null) {
            throw ListingErrors.notFound();
        }
        return new SaleContext(
                id,
                listing.getParkingId(),
                listing.getVehicleId(),
                listing.getTitle(),
                terms.getPrice(),
                terms.isNegotiable(),
                terms.getDepositAmount());
    }

    /** Une annonce en ligne : on peut la signaler, la mettre en favori ou lui écrire. */
    public boolean isVisibleListing(UUID id) {
        return listings.findByIdAndDeletedAtIsNull(id).isPresent() && listings.isVisible(id);
    }

    /** Chemin public de l'annonce, pour les listes de favoris. */
    public String pathOf(UUID id) {
        return byId(id).view().path();
    }

    public java.util.Map<UUID, String> titles(java.util.Collection<UUID> ids) {
        return listings.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(Listing::getId, Listing::getTitle));
    }

    public Fiche byId(UUID id) {
        return fiche(listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound));
    }

    /** Le code court identifie l'annonce même si son titre, donc son adresse, a changé (SEO-02). */
    public Fiche byCode(String code) {
        return fiche(listings.findByShortCodeAndDeletedAtIsNull(code).orElseThrow(ListingErrors::notFound));
    }

    private Fiche fiche(Listing listing) {
        if (!listings.isVisible(listing.getId())) {
            throw ListingErrors.notFound();
        }
        View view = views.of(listing);
        var vehicle = view.vehicle().vehicle();
        UUID categoryId = vehicle.getCategoryId() != null
                ? vehicle.getCategoryId()
                : vehicle.getModelId() == null
                        ? null
                        : referentials
                                .modelInfo(vehicle.getModelId())
                                .orElseThrow()
                                .categoryId();
        var category = referentials.list(ReferentialType.CATEGORIES, null).stream()
                .filter(item -> item.getId().equals(categoryId))
                .findFirst()
                .orElse(null);
        return new Fiche(
                view,
                parkings.of(listing.getParkingId()),
                view.rental() == null ? null : policies.of(listing.getParkingId()),
                category == null ? null : category.getName(),
                category == null ? null : category.getSlug(),
                referentials.list(ReferentialType.EQUIPMENTS, null).stream()
                        .filter(item -> vehicle.getEquipmentIds().contains(item.getId()))
                        .map(item -> item.getName())
                        .toList());
    }
}
