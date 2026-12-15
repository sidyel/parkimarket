package sn.parkimarket.listing.application;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.text.Slugs;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.listing.domain.RentalTerms;
import sn.parkimarket.listing.domain.SaleTerms;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.listing.infrastructure.RentalTermsRepository;
import sn.parkimarket.listing.infrastructure.SaleTermsRepository;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.vehicle.application.VehicleViews;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehiclePhoto;

/** Une annonce avec ses prix, son véhicule, son établissement et ce qui lui manque pour être publiée. */
@Component
@RequiredArgsConstructor
public class ListingViews {

    private final ListingRepository listings;
    private final RentalTermsRepository rentals;
    private final SaleTermsRepository sales;
    private final VehicleViews vehicles;
    private final ParkingAccess parkings;
    private final SettingService settings;

    public enum Missing {
        PHOTOS,
        YEAR,
        FUEL,
        GEARBOX,
        PLATE
    }

    /**
     * @param livePhotos photos montrées au public ; celles du véhicule tant que l'annonce n'est pas publiée
     * @param missing ce qu'il reste à compléter avant de publier
     */
    public record View(
            Listing listing,
            RentalTerms rental,
            SaleTerms sale,
            VehicleViews.View vehicle,
            ParkingAccess.Info parking,
            List<VehiclePhoto> livePhotos,
            List<Missing> missing,
            boolean visible) {

        public String path() {
            return "/vehicule/" + Slugs.of(listing.getTitle()) + "-" + listing.getShortCode();
        }
    }

    public View of(Listing listing) {
        VehicleViews.View vehicle = vehicles.byId(listing.getVehicleId());
        List<VehiclePhoto> live = listing.getLivePhotoIds().isEmpty()
                ? vehicle.photos()
                : vehicles.photosByIds(listing.getLivePhotoIds());
        return new View(
                listing,
                rentals.findById(listing.getId()).orElse(null),
                sales.findById(listing.getId()).orElse(null),
                vehicle,
                parkings.info(listing.getParkingId()),
                live,
                missing(listing.getType(), vehicle),
                listing.getId() != null && listings.isVisible(listing.getId()));
    }

    List<Missing> missing(ListingType type, VehicleViews.View view) {
        Vehicle vehicle = view.vehicle();
        List<Missing> missing = new ArrayList<>();
        if (view.photos().size() < settings.getInt("files.vehicle.min_photos")) {
            missing.add(Missing.PHOTOS);
        }
        if (vehicle.getYear() == null) {
            missing.add(Missing.YEAR);
        }
        if (vehicle.getFuel() == null) {
            missing.add(Missing.FUEL);
        }
        if (vehicle.getGearbox() == null) {
            missing.add(Missing.GEARBOX);
        }
        if (type == ListingType.LOCATION && vehicle.getPlateNumber() == null) {
            missing.add(Missing.PLATE);
        }
        return missing;
    }

    /** Marque, modèle, année et ville. */
    String generatedTitle(UUID vehicleId, UUID parkingId) {
        VehicleViews.View view = vehicles.byId(vehicleId);
        Short year = view.vehicle().getYear();
        String title = view.brandName() + " " + view.modelName() + (year == null ? "" : " " + year) + " à "
                + parkings.info(parkingId).cityName();
        return title.length() > 150 ? title.substring(0, 150) : title;
    }
}
