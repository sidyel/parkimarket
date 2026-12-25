package sn.parkimarket.listing.application;

import org.springframework.http.HttpStatus;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;

public final class ListingErrors {

    /** Il manque des informations pour publier. */
    public static final String INCOMPLETE = "LISTING_INCOMPLETE";

    /** Modification interdite tant que l'annonce est en ligne : il faut d'abord la suspendre. */
    public static final String LOCKED = "LISTING_LOCKED";

    /** Une annonce en ligne a besoin de cette information. */
    public static final String REQUIRED_WHILE_ONLINE = "LISTING_REQUIRES";

    /** SEO-06 : l'annonce retirée a dépassé sa durée de conservation. */
    public static final String GONE = "LISTING_GONE";

    public static final String DUPLICATE = "LISTING_DUPLICATE";

    /** F-CLI-18 : plus de véhicules que le réglage ne le permet, aucun véhicule, ou deux offres différentes. */
    public static final String COMPARE_LIMIT = "COMPARE_LIMIT";

    public static final String COMPARE_EMPTY = "COMPARE_EMPTY";
    public static final String COMPARE_TYPE = "COMPARE_TYPE";
    public static final String INVALID_TRANSITION = "INVALID_STATUS_TRANSITION";

    private ListingErrors() {}

    static ApiException conflict(String code, String detail) {
        return new ApiException(HttpStatus.CONFLICT, code, detail);
    }

    static ApiException invalid(String field) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Valeur invalide : " + field + ".");
    }

    public static final String SEASON_OVERLAP = "SEASON_OVERLAP";

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }

    static void transition(Runnable change) {
        try {
            change.run();
        } catch (IllegalStateException ex) {
            throw conflict(INVALID_TRANSITION, "Cette action n'est pas possible dans ce statut.");
        }
    }
}
