package sn.parkimarket.spot.domain;

import java.util.Arrays;
import java.util.List;

/** Cycle de vie d'une réservation de place (9.6, par analogie avec la location). */
public enum SpotBookingStatus {
    EN_ATTENTE_PAIEMENT,
    CONFIRMEE,
    EN_COURS,
    TERMINEE,
    ANNULEE_CLIENT,
    ANNULEE_PARKING,
    EXPIREE;

    /** Les statuts qui occupent la place : ceux de la contrainte d'exclusion. */
    public static List<String> blockingNames() {
        return Arrays.asList("EN_ATTENTE_PAIEMENT", "CONFIRMEE", "EN_COURS");
    }

    public boolean blocks() {
        return this == EN_ATTENTE_PAIEMENT || this == CONFIRMEE || this == EN_COURS;
    }
}
