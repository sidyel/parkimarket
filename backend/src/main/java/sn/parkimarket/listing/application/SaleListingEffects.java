package sn.parkimarket.listing.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingStatus;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.vehicle.application.VehicleService;

/**
 * Ce qu'une vente change sur les annonces d'un véhicule : suspension de la location pendant un blocage d'achat
 * (F-PRO-22), fermeture de toutes les annonces et statut « vendu » à la conclusion (RG-32). L'appelant a contrôlé les
 * droits.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SaleListingEffects {

    private final ListingRepository listings;
    private final VehicleService vehicles;

    public void suspendRental(UUID vehicleId) {
        current(vehicleId).stream()
                .filter(listing ->
                        listing.getType() == ListingType.LOCATION && listing.getStatus() == ListingStatus.PUBLIEE)
                .forEach(Listing::suspendForPurchase);
    }

    public void resumeRental(UUID vehicleId) {
        current(vehicleId).stream()
                .filter(listing -> listing.getStatus() == ListingStatus.SUSPENDUE && listing.isSuspendedForPurchase())
                .forEach(Listing::resumeAfterPurchase);
    }

    /** RG-32 : toutes les annonces sont fermées et le véhicule passe à « vendu ». */
    public void closeAllAndMarkSold(UUID vehicleId) {
        current(vehicleId).forEach(Listing::archive);
        vehicles.markSold(vehicleId);
    }

    /** Les annonces non archivées du véhicule : ce que la vente hors plateforme va fermer. */
    @Transactional(readOnly = true)
    public List<UUID> currentListingIds(UUID vehicleId) {
        return current(vehicleId).stream().map(Listing::getId).toList();
    }

    private List<Listing> current(UUID vehicleId) {
        return listings.findByVehicleIdAndStatusNot(vehicleId, ListingStatus.ARCHIVEE);
    }
}
