package sn.parkimarket.user.application;

import java.util.List;
import java.util.UUID;

/**
 * F-CLI-06 : chaque module dit ce qui empêche de supprimer un compte (un achat, une place, un litige, de l'argent en
 * cours…). Un module n'appelle jamais le dépôt d'un autre : il répond par son propre service.
 */
public interface AccountBlocker {

    /** @return les motifs de refus de ce module (codes, voir `errors.*` du frontend), vide si rien ne bloque */
    List<String> reasons(UUID userId);
}
