package sn.parkimarket.vehicle.domain;

/** F-PRO-14. « Loué » et « réservé » viendront des réservations, la maintenance au lot 3. */
public enum VehicleStatus {
    DISPONIBLE,
    LOUE,
    RESERVE_ACHAT,
    VENDU,
    EN_MAINTENANCE,
    INACTIF;

    public boolean isManual() {
        return this == DISPONIBLE || this == INACTIF || this == VENDU;
    }
}
