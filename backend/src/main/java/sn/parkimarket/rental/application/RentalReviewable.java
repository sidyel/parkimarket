package sn.parkimarket.rental.application;

import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.review.application.ReviewableTransactions;

/** F-CLI-51, RG-40 : une location terminée peut recevoir un avis de son client. */
@Component
@RequiredArgsConstructor
public class RentalReviewable implements ReviewableTransactions {

    private final ReservationRepository reservations;

    @Override
    public String type() {
        return "LOCATION";
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Reviewable> finished(UUID authorId, UUID transactionId) {
        return reservations
                .findById(transactionId)
                .filter(reservation -> reservation.getClientId().equals(authorId)
                        && reservation.getStatus() == ReservationStatus.TERMINEE)
                .map(reservation -> new Reviewable(
                        reservation.getParkingId(),
                        reservation.getListingId(),
                        reservation.getReturnedAt() != null ? reservation.getReturnedAt() : reservation.getEndAt()));
    }
}
