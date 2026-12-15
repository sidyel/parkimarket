package sn.parkimarket.rental.domain;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Statuts d'une réservation de location (section 9.6). */
public enum ReservationStatus {
    EN_ATTENTE_PAIEMENT,
    EN_ATTENTE_CONFIRMATION,
    CONFIRMEE,
    EN_COURS,
    TERMINEE,
    EXPIREE,
    REFUSEE,
    ANNULEE_CLIENT,
    ANNULEE_PARKING,
    NON_PRESENTE,
    EN_LITIGE;

    /** RG-11 : les seuls statuts qui bloquent le calendrier. */
    private static final Set<ReservationStatus> BLOCKING =
            EnumSet.of(EN_ATTENTE_PAIEMENT, EN_ATTENTE_CONFIRMATION, CONFIRMEE, EN_COURS);

    public boolean blocksCalendar() {
        return BLOCKING.contains(this);
    }

    public static List<String> blockingNames() {
        return BLOCKING.stream().map(Enum::name).sorted().toList();
    }
}
