package sn.parkimarket.messaging.application;

import java.util.UUID;

/**
 * Option C (MKT-14, décision du 16/12/2026) : les coordonnées s'échangent dans la messagerie seulement quand un
 * engagement existe entre ce client et cet établissement. Chaque module qui crée un tel engagement l'annonce ici :
 * location confirmée (lot 3), essai confirmé (4.3), achat bloqué (4.4).
 */
public interface ContactUnlockSource {

    boolean unlocked(UUID clientId, UUID parkingId);
}
