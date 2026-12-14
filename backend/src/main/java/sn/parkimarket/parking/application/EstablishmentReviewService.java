package sn.parkimarket.parking.application;

import java.time.Clock;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.parking.application.EstablishmentNotices.Decision;
import sn.parkimarket.parking.application.EstablishmentService.Dossier;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingStatus;
import sn.parkimarket.parking.infrastructure.ParkingDocumentRepository;
import sn.parkimarket.parking.infrastructure.ParkingRepository;
import sn.parkimarket.user.application.UserService;

/**
 * Décisions de l'administrateur (F-ADM-11, F-ADM-13). Chacune porte la version de la fiche qu'il a lue : si elle
 * a changé, la décision est refusée.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class EstablishmentReviewService {

    public static final String INVALID_TRANSITION = "INVALID_STATUS_TRANSITION";
    public static final String BADGE_CRITERIA = "BADGE_CRITERIA_MISSING";
    private static final String ENTITY = "PARKING";

    private final ParkingRepository parkings;
    private final ParkingDocumentRepository documents;
    private final EstablishmentService establishments;
    private final EstablishmentNotices notices;
    private final UserService users;
    private final AuditService audit;
    private final Clock clock;

    /** @param version version de la fiche affichée à l'administrateur */
    public record Act(UUID id, long version, UUID admin, String ip) {}

    @Transactional(readOnly = true)
    public Page<Parking> search(String text, ParkingStatus status, int page, int size) {
        String query = text == null ? "" : text.strip().toLowerCase(Locale.ROOT);
        // En attente : les plus anciennes demandes d'abord.
        Sort sort = status == ParkingStatus.EN_ATTENTE_VALIDATION
                ? Sort.by(Sort.Direction.ASC, "submittedAt", "id")
                : Sort.by(Sort.Direction.DESC, "submittedAt", "id");
        return parkings.search(
                "%" + query.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%",
                status,
                PageRequest.of(page, size, sort));
    }

    @Transactional(readOnly = true)
    public Dossier get(UUID id) {
        return establishments.dossier(find(id));
    }

    /** RG-04 et F-ADM-11 : un dossier incomplet ne se valide pas. */
    public Dossier approve(Act act) {
        Parking parking = current(act);
        Dossier dossier = establishments.dossier(parking);
        if (!dossier.missing().isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, EstablishmentService.INCOMPLETE, "Le dossier est incomplet.");
        }
        apply(() -> parking.approve(act.admin(), clock.instant()));
        documents.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(act.id()).forEach(document -> document.accept());
        users.grantOwner(parking.getOwnerId());
        return decided(act, parking, "ESTABLISHMENT_APPROVED", null, Decision.VALIDATED);
    }

    public Dossier reject(Act act, String reason) {
        Parking parking = current(act);
        apply(() -> parking.reject(reason.strip(), act.admin(), clock.instant()));
        return decided(act, parking, "ESTABLISHMENT_REJECTED", reason, Decision.REJECTED);
    }

    public Dossier suspend(Act act, String reason) {
        Parking parking = current(act);
        apply(() -> parking.suspend(reason.strip(), act.admin(), clock.instant()));
        return decided(act, parking, "ESTABLISHMENT_SUSPENDED", reason, Decision.SUSPENDED);
    }

    public Dossier reactivate(Act act) {
        Parking parking = current(act);
        apply(() -> parking.reactivate(act.admin(), clock.instant()));
        return decided(act, parking, "ESTABLISHMENT_REACTIVATED", null, Decision.REACTIVATED);
    }

    public Dossier verify(Act act) {
        Parking parking = current(act);
        if (!EstablishmentService.badgeReady(establishments.dossier(parking))) {
            throw new ApiException(
                    HttpStatus.CONFLICT, BADGE_CRITERIA, "Le badge demande le NINEA et le RCCM, avec leurs pièces.");
        }
        apply(parking::verify);
        documents.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(act.id()).forEach(document -> document.accept());
        return decided(act, parking, "ESTABLISHMENT_VERIFIED", null, null);
    }

    /** Le retrait du badge a toujours un motif, gardé dans le journal. */
    public Dossier unverify(Act act, String reason) {
        Parking parking = current(act);
        apply(parking::unverify);
        return decided(act, parking, "ESTABLISHMENT_UNVERIFIED", reason, null);
    }

    /** Contrôle terminé : les pièces déposées sont acceptées, le badge ne change pas. */
    public Dossier dismissRecheck(Act act) {
        Parking parking = current(act);
        apply(parking::dismissRecheck);
        documents.findByParkingIdAndDeletedAtIsNullOrderByCreatedAt(act.id()).forEach(document -> document.accept());
        return decided(act, parking, "ESTABLISHMENT_RECHECK_DISMISSED", null, null);
    }

    /** « À traiter » : les plus anciens d'abord. */
    @Transactional(readOnly = true)
    public Page<Parking> toRecheck(int size) {
        return parkings.findByRecheckRequestedAtIsNotNullAndDeletedAtIsNull(
                PageRequest.of(0, size, Sort.by("recheckRequestedAt", "id")));
    }

    private Dossier decided(Act act, Parking parking, String action, String reason, Decision decision) {
        // Écrit tout de suite : une décision simultanée échoue ici.
        parkings.saveAndFlush(parking);
        Map<String, Object> after = reason == null
                ? Map.of("status", parking.getStatus(), "verified", parking.isVerified())
                : Map.of("status", parking.getStatus(), "verified", parking.isVerified(), "reason", reason.strip());
        audit.record(action, ENTITY, act.id(), null, after, act.ip());
        if (decision != null) {
            notices.tell(parking, decision);
        }
        return establishments.dossier(parking);
    }

    private Parking current(Act act) {
        Parking parking = find(act.id());
        if (parking.getVersion() != act.version()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    ErrorCode.CONCURRENT_MODIFICATION,
                    "Cette fiche a changé entre-temps. Rechargez-la.");
        }
        return parking;
    }

    private Parking find(UUID id) {
        return parkings.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    private static void apply(Runnable transition) {
        try {
            transition.run();
        } catch (IllegalStateException ex) {
            throw new ApiException(
                    HttpStatus.CONFLICT, INVALID_TRANSITION, "Cette action n'est pas possible dans ce statut.");
        }
    }
}
