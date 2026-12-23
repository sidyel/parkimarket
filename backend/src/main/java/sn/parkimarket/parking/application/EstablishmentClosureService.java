package sn.parkimarket.parking.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.infrastructure.ParkingRepository;

/**
 * F-CLI-06 : « Fermer mon établissement ». Mêmes refus que la suppression du compte : location, achat, place ou
 * litige en cours, argent dû dans un sens ou dans l'autre. Le propriétaire confirme en recopiant le nom.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class EstablishmentClosureService {

    public static final String NOT_CLOSABLE = "ESTABLISHMENT_NOT_CLOSABLE";

    private final ParkingRepository parkings;
    private final ParkingAccess access;
    private final List<ParkingBlocker> blockers;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<String> reasons(UUID ownerId, UUID parkingId) {
        access.requireOwner(ownerId, parkingId, true);
        return blockers.stream()
                .flatMap(blocker -> blocker.parkingReasons(parkingId).stream())
                .distinct()
                .toList();
    }

    public void close(UUID ownerId, UUID parkingId, String confirmName, String ip) {
        List<String> reasons = reasons(ownerId, parkingId);
        Parking parking = parkings.findByIdAndDeletedAtIsNull(parkingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (confirmName == null
                || !confirmName.strip().equalsIgnoreCase(parking.getName().strip())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "CONFIRMATION_MISMATCH",
                    "Recopiez le nom de l'établissement pour confirmer.");
        }
        if (!reasons.isEmpty()) {
            throw new ApiException(
                            HttpStatus.CONFLICT,
                            NOT_CLOSABLE,
                            "Cet établissement ne peut pas être fermé pour le moment.")
                    .with("reasons", reasons);
        }
        parking.close(clock.instant());
        audit.record(
                "ESTABLISHMENT_CLOSED",
                "PARKING",
                parkingId,
                Map.of("status", parking.getStatus().name()),
                Map.of("closed", true),
                ip);
    }
}
