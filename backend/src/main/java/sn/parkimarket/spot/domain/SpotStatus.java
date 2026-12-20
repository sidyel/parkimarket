package sn.parkimarket.spot.domain;

/** État géré par l'établissement ; « réservée » et « occupée » se déduisent des réservations (F-PRO-52). */
public enum SpotStatus {
    DISPONIBLE,
    HORS_SERVICE
}
