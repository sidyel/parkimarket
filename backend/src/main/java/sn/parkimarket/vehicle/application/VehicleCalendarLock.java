package sn.parkimarket.vehicle.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.vehicle.infrastructure.VehicleRepository;

/**
 * Verrou du calendrier d'un véhicule (RG-10). Une contrainte d'exclusion ne couvre qu'une table : toute
 * écriture dans le calendrier (réservation ou maintenance) verrouille d'abord la ligne du véhicule, vérifie
 * l'autre table, puis écrit. Les contraintes de chaque table restent le dernier rempart.
 */
@Service
@RequiredArgsConstructor
public class VehicleCalendarLock {

    private final VehicleRepository vehicles;

    /** Jusqu'à la fin de la transaction de l'appelant. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(UUID vehicleId) {
        vehicles.lockById(vehicleId)
                .orElseThrow(
                        () -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Véhicule introuvable."));
    }
}
