package sn.parkimarket.parking.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.parking.domain.ParkingStatus;
import sn.parkimarket.parking.infrastructure.ParkingRepository;

/** Droits sur un établissement, pour les autres modules (SEC-03). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParkingAccess {

    private final ParkingRepository parkings;
    private final ReferentialService referentials;

    /** @param verified badge « vérifié » : les annonces sont publiées sans modération (F-PRO-24) */
    public record Info(
            UUID id,
            UUID ownerId,
            String name,
            String slug,
            UUID cityId,
            String cityName,
            String citySlug,
            UUID districtId,
            boolean verified,
            boolean acceptsCash) {}

    public Info info(UUID parkingId) {
        var parking = parkings.findById(parkingId).orElseThrow();
        var city = referentials.city(parking.getCityId());
        return new Info(
                parking.getId(),
                parking.getOwnerId(),
                parking.getName(),
                parking.getSlug(),
                parking.getCityId(),
                city.getName(),
                city.getSlug(),
                parking.getDistrictId(),
                parking.isVerified(),
                parking.isAcceptsCash());
    }

    /** Propriétaire de l'établissement, pour le prévenir. */
    public UUID ownerOf(UUID parkingId) {
        return parkings.findById(parkingId).orElseThrow().getOwnerId();
    }

    /**
     * L'établissement validé ou suspendu de cette personne ; tout autre est « introuvable ».
     *
     * @param write refuse aussi un établissement suspendu, en lecture seule
     */
    public void require(UUID ownerId, UUID parkingId, boolean write) {
        ParkingStatus status = parkings.findByIdAndDeletedAtIsNull(parkingId)
                .filter(parking -> parking.getOwnerId().equals(ownerId))
                .map(parking -> parking.getStatus())
                .filter(found -> found == ParkingStatus.VALIDE || found == ParkingStatus.SUSPENDU)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (write && status != ParkingStatus.VALIDE) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    EstablishmentService.LOCKED,
                    "Le statut de l'établissement ne permet pas cette modification.");
        }
    }
}
