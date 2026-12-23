package sn.parkimarket.rental.application;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.parking.application.ParkingBlocker;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.RentalDisputeRepository;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.AccountBlocker;

/** F-CLI-06 : une location en cours ou un litige ouvert empêche de supprimer le compte ou de fermer l'établissement. */
@Component
@RequiredArgsConstructor
@Transactional(readOnly = true)
class RentalBlockers implements AccountBlocker, ParkingBlocker {

    static final String OPEN_RENTAL = "OPEN_RENTAL";
    static final String OPEN_DISPUTE = "OPEN_DISPUTE";
    private static final Set<ReservationStatus> OPEN = EnumSet.of(
            ReservationStatus.EN_ATTENTE_PAIEMENT,
            ReservationStatus.EN_ATTENTE_CONFIRMATION,
            ReservationStatus.CONFIRMEE,
            ReservationStatus.EN_COURS,
            ReservationStatus.EN_LITIGE);

    private final ReservationRepository reservations;
    private final RentalDisputeRepository disputes;

    @Override
    public List<String> reasons(UUID userId) {
        List<String> reasons = new ArrayList<>();
        if (reservations.existsByClientIdAndStatusIn(userId, OPEN)) {
            reasons.add(OPEN_RENTAL);
        }
        if (disputes.openForClient(userId)) {
            reasons.add(OPEN_DISPUTE);
        }
        return reasons;
    }

    @Override
    public List<String> parkingReasons(UUID parkingId) {
        List<String> reasons = new ArrayList<>();
        if (reservations.existsByParkingIdAndStatusIn(parkingId, OPEN)) {
            reasons.add(OPEN_RENTAL);
        }
        if (disputes.openForParking(parkingId)) {
            reasons.add(OPEN_DISPUTE);
        }
        return reasons;
    }
}
