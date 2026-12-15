package sn.parkimarket.parking.application;

import java.util.UUID;

/** Le profil d'un établissement a changé : les titres générés qui citent sa ville sont à refaire. */
public record ParkingProfileChanged(UUID parkingId) {}
