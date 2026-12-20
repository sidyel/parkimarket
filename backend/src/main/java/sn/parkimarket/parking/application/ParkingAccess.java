package sn.parkimarket.parking.application;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingManager;
import sn.parkimarket.parking.domain.ParkingStatus;
import sn.parkimarket.parking.infrastructure.ParkingManagerRepository;
import sn.parkimarket.parking.infrastructure.ParkingRepository;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** Droits sur un établissement, pour les autres modules (SEC-03). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ParkingAccess {

    private final ParkingRepository parkings;
    private final ReferentialService referentials;
    private final ParkingManagerRepository managers;
    private final UserService users;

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

    /** MKT-14 : numéro professionnel de l'établissement, pour le lien WhatsApp. */
    public String phoneOf(UUID parkingId) {
        return parkings.findById(parkingId).orElseThrow().getPhone();
    }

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

    /** RG-30 : durée de blocage d'achat réglée par l'établissement, s'il en a choisi une. */
    public Optional<Integer> purchaseHoldHours(UUID parkingId) {
        return Optional.ofNullable(parkings.findById(parkingId).orElseThrow().getPurchaseHoldHours());
    }

    @Transactional
    public void changePurchaseHoldHours(UUID parkingId, Integer hours) {
        parkings.findById(parkingId).orElseThrow().changePurchaseHoldHours(hours);
    }

    /** F-CLI-40 : les établissements validés d'une ville, ou de toutes les villes si {@code cityId} est vide. */
    public List<Info> openIn(UUID cityId) {
        return parkings.findOpen(cityId, org.springframework.data.domain.PageRequest.of(0, 200)).stream()
                .map(parking -> info(parking.getId()))
                .toList();
    }

    /** Les établissements d'un propriétaire. */
    public List<UUID> idsOwnedBy(UUID ownerId) {
        return parkings.findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(ownerId).stream()
                .map(sn.parkimarket.parking.domain.Parking::getId)
                .toList();
    }

    /** Propriétaire de l'établissement, pour le prévenir. */
    public UUID ownerOf(UUID parkingId) {
        return parkings.findById(parkingId).orElseThrow().getOwnerId();
    }

    /**
     * L'établissement validé ou suspendu que cette personne possède ou gère (matrice 2.1 : opérations) ; tout autre
     * est « introuvable ».
     *
     * @param write refuse aussi un établissement suspendu, en lecture seule
     */
    public void require(UUID userId, UUID parkingId, boolean write) {
        check(userId, parkingId, write, true);
    }

    /** Comme {@link #require}, pour ce qui reste au propriétaire : paramètres et gestionnaires (matrice 2.1). */
    public void requireOwner(UUID userId, UUID parkingId, boolean write) {
        check(userId, parkingId, write, false);
    }

    /** Propriétaire et gestionnaires actifs, pour les messages sur les opérations (13.2). */
    public List<UUID> staffOf(UUID parkingId) {
        List<UUID> staff = new ArrayList<>();
        staff.add(ownerOf(parkingId));
        managers.findByParkingIdAndActiveTrueOrderByCreatedAt(parkingId).stream()
                .map(ParkingManager::getUserId)
                .filter(Objects::nonNull)
                .forEach(staff::add);
        return staff;
    }

    /** Établissement validé, dont le propriétaire est actif : on peut en devenir gestionnaire. */
    boolean open(UUID parkingId) {
        return parkings.findByIdAndDeletedAtIsNull(parkingId)
                .filter(parking -> parking.getStatus() == ParkingStatus.VALIDE && ownerActive(parking))
                .isPresent();
    }

    public record Workspace(
            UUID id, String name, String slug, ParkingStatus status, String statusReason, boolean owner) {}

    public List<Workspace> workspace(UUID userId) {
        List<Workspace> result = new ArrayList<>();
        parkings.findByOwnerIdAndDeletedAtIsNullOrderByCreatedAtDesc(userId).stream()
                .filter(parking -> open(parking.getStatus()))
                .forEach(parking -> result.add(workspaceOf(parking, true)));
        managers.findByUserIdAndActiveTrue(userId).stream()
                .map(row -> parkings.findByIdAndDeletedAtIsNull(row.getParkingId()))
                .flatMap(Optional::stream)
                .filter(parking -> open(parking.getStatus()) && ownerActive(parking))
                .sorted(Comparator.comparing(Parking::getName))
                .forEach(parking -> result.add(workspaceOf(parking, false)));
        return result;
    }

    private void check(UUID userId, UUID parkingId, boolean write, boolean managersAllowed) {
        ParkingStatus status = parkings.findByIdAndDeletedAtIsNull(parkingId)
                .filter(parking -> parking.getOwnerId().equals(userId)
                        || (managersAllowed
                                && managers.existsByParkingIdAndUserIdAndActiveTrue(parkingId, userId)
                                && ownerActive(parking)))
                .map(Parking::getStatus)
                .filter(ParkingAccess::open)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (write && status != ParkingStatus.VALIDE) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    EstablishmentService.LOCKED,
                    "Le statut de l'établissement ne permet pas cette modification.");
        }
    }

    private boolean ownerActive(Parking parking) {
        return users.findById(parking.getOwnerId()).filter(User::canSignIn).isPresent();
    }

    private static boolean open(ParkingStatus status) {
        return status == ParkingStatus.VALIDE || status == ParkingStatus.SUSPENDU;
    }

    private static Workspace workspaceOf(Parking parking, boolean owner) {
        return new Workspace(
                parking.getId(),
                parking.getName(),
                parking.getSlug(),
                parking.getStatus(),
                parking.getStatusReason(),
                owner);
    }
}
