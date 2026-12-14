package sn.parkimarket.common.security;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * État actuel d'un compte, lu à chaque requête connectée et jamais mis en cache : une suspension
 * (F-ADM-10) ou un nouveau rôle (section 2) s'appliquent sans attendre un nouveau jeton. Le module
 * des utilisateurs l'implémente.
 */
public interface AccountStates {

    /** @return vide si le compte n'existe pas */
    Optional<AccountState> find(UUID userId);

    /** @param active faux pour un compte suspendu ou supprimé */
    record AccountState(boolean active, Set<String> roles) {}
}
