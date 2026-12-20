package sn.parkimarket.vehicle.application;

import java.util.UUID;

/**
 * F-PRO-13 : l'assurance du véhicule vient d'être jugée valable ou expirée. Le module des annonces suspend ou remet en
 * ligne l'annonce de location.
 */
public record VehicleInsuranceChecked(UUID vehicleId, boolean valid) {}
