package sn.parkimarket.vehicle.application;

import sn.parkimarket.vehicle.domain.Vehicle;

/** Ce que les annonces d'un véhicule imposent à ses modifications ; réalisé par le module des annonces. */
public interface VehicleListings {

    /** Refuse une modification qu'une annonce en ligne interdit, avant qu'elle soit appliquée. */
    void checkChange(Vehicle vehicle, Vehicle.Details next);

    /** @param remaining photos qui resteraient après la suppression */
    void checkPhotoRemoval(Vehicle vehicle, int remaining);

    void vehicleChanged(Vehicle vehicle);

    void photosChanged(Vehicle vehicle);

    void vehicleDeleted(Vehicle vehicle);
}
