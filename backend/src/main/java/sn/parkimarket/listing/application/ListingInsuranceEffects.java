package sn.parkimarket.listing.application;

import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingStatus;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.vehicle.application.VehicleInsuranceChecked;

/** F-PRO-13 : l'annonce de location d'un véhicule dont l'assurance est expirée est suspendue, puis remise en ligne. */
@Component
@RequiredArgsConstructor
class ListingInsuranceEffects {

    private final ListingRepository listings;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    void onChecked(VehicleInsuranceChecked event) {
        for (Listing listing : listings.findByVehicleIdAndStatusNot(event.vehicleId(), ListingStatus.ARCHIVEE)) {
            if (event.valid() && listing.getStatus() == ListingStatus.SUSPENDUE && listing.isSuspendedForInsurance()) {
                listing.resumeAfterInsurance();
            } else if (!event.valid()
                    && listing.getType() == ListingType.LOCATION
                    && listing.getStatus() == ListingStatus.PUBLIEE) {
                listing.suspendForInsurance();
            }
        }
    }
}
