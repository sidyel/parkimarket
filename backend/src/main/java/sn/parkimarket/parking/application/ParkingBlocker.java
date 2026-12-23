package sn.parkimarket.parking.application;

import java.util.List;
import java.util.UUID;

/** Fermeture d'un établissement : ce qui l'empêche, module par module (mêmes refus que la suppression du compte). */
public interface ParkingBlocker {

    List<String> parkingReasons(UUID parkingId);
}
