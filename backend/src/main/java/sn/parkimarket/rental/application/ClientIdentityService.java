package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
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
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.IdentityReviewService;
import sn.parkimarket.user.application.IdentityService;
import sn.parkimarket.user.application.UserService;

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

    /** F-CLI-05 : validation au guichet, sur présentation des originaux. Un doute se règle avec l'administrateur. */
    public ClientView approveAtCounter(UUID ownerId, UUID reservationId, UUID documentId, String ip) {
        Reservation reservation = visible(ownerId, reservationId, true);
        reviews.approve(ownerId, reservation.getParkingId(), reservation.getClientId(), documentId, ip);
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
