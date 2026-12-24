package sn.parkimarket.rental.domain;

import java.util.EnumSet;
import java.util.Set;

/** Cycle de vie d'une demande de prolongation (F-CLI-27, section 9.6). */
public enum ExtensionStatus {
    /** Attend la réponse de l'établissement ; rien n'est bloqué. */
    DEMANDEE,
    /** Acceptée ; la nouvelle fin bloque le calendrier jusqu'au paiement en ligne. */
    A_PAYER,
    /** En vigueur : la réservation a sa nouvelle fin. */
    APPLIQUEE,
    REFUSEE,
    /** Sans réponse de l'établissement dans le délai, ou la location s'est terminée avant. */
    EXPIREE,
    /** Acceptée mais pas payée à temps : l'ancienne date de fin est revenue. */
    NON_PAYEE;

    private static final Set<ExtensionStatus> OPEN = EnumSet.of(DEMANDEE, A_PAYER);

    public boolean isOpen() {
        return OPEN.contains(this);
    }
}
