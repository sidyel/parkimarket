package sn.parkimarket.vehicle.domain;

public enum VehicleDocumentType {
    CARTE_GRISE,
    ASSURANCE,
    VISITE_TECHNIQUE;

    /** F-PRO-12 : l'assurance et la visite technique ont une date d'expiration. */
    public boolean expires() {
        return this != CARTE_GRISE;
    }
}
