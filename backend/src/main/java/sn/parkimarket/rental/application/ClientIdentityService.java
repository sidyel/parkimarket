package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.IdentityReviewService;
import sn.parkimarket.user.application.IdentityService;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.IdentityDocumentType;

/**
 * Ce qu'un établissement voit de son client : l'identité, la photo de profil et, au guichet, la validation des
 * originaux. Seulement pour une réservation active ou récente de cet établissement.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ClientIdentityService {

    /** Réservations payées ou acceptées, en cours ou terminées : celles pour lesquelles le client est connu. */
    private static final Set<ReservationStatus> ACTIVE = EnumSet.of(
            ReservationStatus.EN_ATTENTE_CONFIRMATION, ReservationStatus.CONFIRMEE, ReservationStatus.EN_COURS);

    private static final Set<ReservationStatus> RECENT =
            EnumSet.of(ReservationStatus.TERMINEE, ReservationStatus.NON_PRESENTE, ReservationStatus.EN_LITIGE);

    /**
     * @param avatarId identifiant de la photo dans le stockage, {@code null} sans photo
     * @param verifiedHere identité vérifiée pour cet établissement : par l'administrateur, ou à son propre guichet
     */
    public record ClientView(IdentityService.Overview identity, String avatarId, boolean verifiedHere) {}

    private final ReservationRepository reservations;
    private final ParkingAccess parkings;
    private final IdentityService identity;
    private final IdentityReviewService reviews;
    private final UserService users;
    private final SettingService settings;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ClientView view(UUID ownerId, UUID reservationId) {
        Reservation reservation = visible(ownerId, reservationId, false);
        return new ClientView(
                identity.overview(reservation.getClientId()),
                users.findById(reservation.getClientId()).orElseThrow().getAvatarPublicId(),
                identity.isVerified(reservation.getClientId(), reservation.getParkingId()));
    }

    /**
     * F-CLI-05, RG-14 : « J'ai vu les originaux », au moment de la remise, que le client ait déposé ses pièces ou non.
     * Le permis doit être valable jusqu'à la fin de la location.
     */
    public ClientView verifyAtCounter(
            UUID ownerId,
            UUID reservationId,
            IdentityDocumentType identityType,
            LocalDate licenseExpiresOn,
            String ip) {
        Reservation reservation = visible(ownerId, reservationId, true);
        if (reservation.getStatus() != ReservationStatus.CONFIRMEE) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    IdentityReviewService.INVALID_TRANSITION,
                    "Les originaux se contrôlent sur une réservation confirmée, avant la remise.");
        }
        if (identityType.isLicense()) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ErrorCode.VALIDATION_ERROR,
                    "Choisissez une carte d'identité ou un passeport.");
        }
        if (licenseExpiresOn.isBefore(LocalDate.ofInstant(reservation.getEndAt(), BusinessTime.ZONE))) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ReservationService.LICENSE_EXPIRED,
                    "Le permis expire avant la fin de la location.");
        }
        if (!identity.isVerified(reservation.getClientId(), reservation.getParkingId())) {
            reviews.attestAtCounter(
                    ownerId, reservation.getParkingId(), reservation.getClientId(), identityType, licenseExpiresOn, ip);
        }
        return view(ownerId, reservationId);
    }

    private Reservation visible(UUID ownerId, UUID reservationId, boolean write) {
        Reservation reservation = reservations.findById(reservationId).orElseThrow(ClientIdentityService::notFound);
        parkings.require(ownerId, reservation.getParkingId(), write);
        if (!canSee(reservation)) {
            throw notFound();
        }
        return reservation;
    }

    boolean canSee(Reservation reservation) {
        if (ACTIVE.contains(reservation.getStatus())) {
            return true;
        }
        Duration recent = Duration.ofDays(settings.getInt("identity.recent_days"));
        return RECENT.contains(reservation.getStatus())
                && !reservation.getEndAt().plus(recent).isBefore(clock.instant());
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }
}
