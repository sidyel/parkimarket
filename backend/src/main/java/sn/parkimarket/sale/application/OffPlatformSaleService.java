package sn.parkimarket.sale.application;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.listing.application.SaleListingEffects;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.sale.domain.PurchaseStatus;
import sn.parkimarket.sale.infrastructure.PriceOfferRepository;
import sn.parkimarket.sale.infrastructure.PurchaseHoldRepository;
import sn.parkimarket.sale.infrastructure.TestDriveRepository;
import sn.parkimarket.vehicle.application.VehicleService;
import sn.parkimarket.vehicle.domain.VehicleStatus;

/**
 * F-PRO-43 : l'établissement déclare qu'un véhicule a été vendu ailleurs. Les annonces sont fermées, sans commission. Si
 * un client de la plateforme avait demandé un essai ou fait une offre, l'administrateur est alerté (8.5).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class OffPlatformSaleService {

    public static final String ALERT = "SALE_OFF_PLATFORM";
    public static final String ACTIVE_HOLD = "SALE_ACTIVE_HOLD";
    public static final String ALREADY_SOLD = "VEHICLE_ALREADY_SOLD";

    private final VehicleService vehicles;
    private final ParkingAccess parkings;
    private final PurchaseHoldRepository holds;
    private final TestDriveRepository testDrives;
    private final PriceOfferRepository offers;
    private final SaleListingEffects listingEffects;
    private final AdminAlertService alerts;
    private final AuditService audit;

    /** @return vrai si l'administrateur a été alerté (essai ou offre d'un client de la plateforme) */
    public boolean declare(UUID userId, UUID vehicleId, String note, String ip) {
        var vehicle = vehicles.get(userId, vehicleId).vehicle();
        parkings.require(userId, vehicle.getParkingId(), true);
        if (vehicle.getStatus() == VehicleStatus.VENDU) {
            throw new ApiException(HttpStatus.CONFLICT, ALREADY_SOLD, "Ce véhicule est déjà vendu.");
        }
        if (holds.existsByVehicleIdAndStatusIn(
                vehicleId, List.of(PurchaseStatus.ACOMPTE_EN_ATTENTE, PurchaseStatus.BLOQUEE))) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    ACTIVE_HOLD,
                    "Un client a bloqué ce véhicule : concluez la vente sur ParkiMarket ou attendez la fin du blocage.");
        }
        List<UUID> listingIds = listingEffects.currentListingIds(vehicleId);
        boolean suspicious = !listingIds.isEmpty()
                && (testDrives.existsByListingIdIn(listingIds) || offers.existsByListingIdIn(listingIds));
        listingEffects.closeAllAndMarkSold(vehicleId);
        audit.record(
                "VEHICLE_SOLD_ELSEWHERE",
                "VEHICLE",
                vehicleId,
                null,
                Map.of("note", note == null ? "" : note, "suspicious", suspicious),
                ip);
        if (suspicious) {
            alerts.open(
                    ALERT,
                    "VEHICLE",
                    vehicleId,
                    vehicle.getParkingId(),
                    "Véhicule déclaré vendu hors plateforme après un essai ou une offre d'un client de ParkiMarket");
        }
        return suspicious;
    }
}
