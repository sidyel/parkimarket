package sn.parkimarket.rental.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.messaging.application.ContactUnlockSource;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/** Option C : une location confirmée entre ce client et cet établissement ouvre l'échange des coordonnées. */
@Component
@RequiredArgsConstructor
class RentalContactUnlock implements ContactUnlockSource {

    private static final List<ReservationStatus> COMMITTED = List.of(
            ReservationStatus.CONFIRMEE,
            ReservationStatus.EN_COURS,
            ReservationStatus.TERMINEE,
            ReservationStatus.EN_LITIGE);

    private final ReservationRepository reservations;

    @Override
    @Transactional(readOnly = true)
    public boolean unlocked(UUID clientId, UUID parkingId) {
        return reservations.existsByClientIdAndParkingIdAndStatusIn(clientId, parkingId, COMMITTED);
    }
}
