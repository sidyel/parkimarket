package sn.parkimarket.user.application;

import java.util.UUID;

/** F-CLI-06 : chaque module efface les données personnelles qu'il garde, sans toucher à l'historique financier. */
public interface AccountEraser {

    void erase(UUID userId);
}
