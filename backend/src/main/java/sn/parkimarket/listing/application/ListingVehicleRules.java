package sn.parkimarket.listing.application;

import java.time.Clock;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingStatus;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.parking.application.ParkingProfileChanged;
import sn.parkimarket.vehicle.application.VehicleListings;
import sn.parkimarket.vehicle.application.VehicleViews;
import sn.parkimarket.vehicle.domain.Vehicle;
import sn.parkimarket.vehicle.domain.VehiclePhoto;

/** Règles que les annonces imposent au véhicule, et effets de ses modifications sur elles. */
@Component
@RequiredArgsConstructor
class ListingVehicleRules implements VehicleListings {

    private final ListingRepository listings;
    private final ListingViews views;
    private final VehicleViews vehicles;
    private final ParkingAccess parkings;
    private final SettingService settings;
    private final Clock clock;

    @Override
    public void checkChange(Vehicle vehicle, Vehicle.Details next) {
        List<Listing> online = online(vehicle);
        if (online.isEmpty()) {
            return;
        }
        boolean rented = online.stream().anyMatch(listing -> listing.getType() == ListingType.LOCATION);
        if (next.year() == null || next.fuel() == null || next.gearbox() == null || rented && next.unregistered()) {
            throw ListingErrors.conflict(
                    ListingErrors.REQUIRED_WHILE_ONLINE, "Une annonce en ligne a besoin de cette information.");
        }
        boolean published = online.stream().anyMatch(listing -> listing.getStatus() == ListingStatus.PUBLIEE);
        if (published && !parkings.info(vehicle.getParkingId()).verified() && identityChanges(vehicle, next)) {
            throw ListingErrors.conflict(ListingErrors.LOCKED, "Suspendez l'annonce pour modifier ces informations.");
        }
    }

    @Override
    public void checkPhotoRemoval(Vehicle vehicle, int remaining) {
        if (!online(vehicle).isEmpty() && remaining < settings.getInt("files.vehicle.min_photos")) {
            throw ListingErrors.conflict(
                    ListingErrors.REQUIRED_WHILE_ONLINE, "Une annonce en ligne garde un minimum de photos.");
        }
    }

    @Override
    public void vehicleChanged(Vehicle vehicle) {
        current(vehicle)
                .forEach(listing -> listing.retitle(views.generatedTitle(vehicle.getId(), listing.getParkingId())));
    }

    @Override
    public void photosChanged(Vehicle vehicle) {
        List<java.util.UUID> photos = vehicles.byId(vehicle.getId()).photos().stream()
                .map(VehiclePhoto::getId)
                .toList();
        boolean trusted = parkings.info(vehicle.getParkingId()).verified();
        for (Listing listing : current(vehicle)) {
            if (listing.getStatus() == ListingStatus.EN_MODERATION) {
                listing.resubmitted(clock.instant());
            } else if (listing.getStatus() == ListingStatus.PUBLIEE && !trusted) {
                listing.proposePhotos(!photos.equals(listing.getLivePhotoIds()));
            } else {
                listing.publishPhotos(photos);
            }
        }
    }

    @Override
    public void vehicleDeleted(Vehicle vehicle) {
        current(vehicle).forEach(Listing::archive);
    }

    @EventListener
    void parkingChanged(ParkingProfileChanged event) {
        listings.findByParkingIdAndStatusNotOrderByCreatedAtDesc(event.parkingId(), ListingStatus.ARCHIVEE)
                .forEach(listing -> listing.retitle(views.generatedTitle(listing.getVehicleId(), event.parkingId())));
    }

    private List<Listing> current(Vehicle vehicle) {
        return listings.findByVehicleIdAndStatusNot(vehicle.getId(), ListingStatus.ARCHIVEE);
    }

    private List<Listing> online(Vehicle vehicle) {
        return current(vehicle).stream()
                .filter(listing -> listing.getStatus() == ListingStatus.PUBLIEE
                        || listing.getStatus() == ListingStatus.EN_MODERATION)
                .toList();
    }

    /** Marque, modèle, année et immatriculation ; le châssis quand il en tient lieu. */
    private static boolean identityChanges(Vehicle vehicle, Vehicle.Details next) {
        boolean typed = next.modelId() == null;
        Integer year = vehicle.getYear() == null ? null : vehicle.getYear().intValue();
        return !Objects.equals(vehicle.getModelId(), next.modelId())
                || typed
                        && (!next.brandName().strip().equals(vehicle.getBrandName())
                                || !next.modelName().strip().equals(vehicle.getModelName()))
                || !Objects.equals(year, next.year())
                || vehicle.isUnregistered() != next.unregistered()
                || !next.unregistered()
                        && !Objects.equals(vehicle.getPlateNumber(), Vehicle.normalize(next.plateNumber()))
                || next.unregistered() && !Objects.equals(vehicle.getVin(), Vehicle.normalize(next.vin()));
    }
}
