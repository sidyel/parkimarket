package sn.parkimarket.spot.application;

import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.payment.application.PaymentTransactions;
import sn.parkimarket.payment.domain.PaymentPurpose;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.infrastructure.ParkingSpotRepository;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/** Ce que le paiement en ligne fait d'une réservation de place : même port que la location. */
@Component
@RequiredArgsConstructor
@Transactional
class SpotBookingPayments implements PaymentTransactions {

    public static final String NOT_PAYABLE = "RESERVATION_NOT_PAYABLE";

    private final SpotBookingRepository bookings;
    private final ParkingSpotRepository spots;
    private final SpotNotices notices;
    private final SpotSubscriptionEnding subscriptions;
    private final java.time.Clock clock;

    @Override
    public TransactionType type() {
        return TransactionType.PLACE;
    }

    @Override
    @Transactional(readOnly = true)
    public Payable payable(UUID transactionId, UUID payerId, Instant now) {
        SpotBooking booking = bookings.findById(transactionId)
                .filter(found -> found.getClientId().equals(payerId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (booking.getPaymentMode() == PaymentMode.ESPECES
                || booking.getStatus() != SpotBookingStatus.EN_ATTENTE_PAIEMENT
                || booking.getPaymentExpiresAt() == null
                || !booking.getPaymentExpiresAt().isAfter(now)) {
            throw new ApiException(HttpStatus.CONFLICT, NOT_PAYABLE, "Cette réservation n'attend plus de paiement.");
        }
        return new Payable(
                booking.getParkingId(),
                booking.getOnlineAmount(),
                "Place " + booking.getReference(),
                booking.getPaymentExpiresAt(),
                booking.getPaymentMode() == PaymentMode.MIXTE ? PaymentPurpose.ACOMPTE : PaymentPurpose.TOTAL);
    }

    /**
     * Payé à temps : la réservation est confirmée. Payé après l'expiration : rétablie si la place est encore libre,
     * sinon à rembourser.
     */
    @Override
    public PaidOutcome onPaid(UUID transactionId) {
        SpotBooking booking = bookings.lockById(transactionId).orElseThrow();
        if (booking.getStatus() == SpotBookingStatus.EN_ATTENTE_PAIEMENT) {
            booking.markPaid();
            spots.findById(booking.getSpotId()).ifPresent(spot -> notices.booked(booking, spot));
            return PaidOutcome.PAID;
        }
        if (booking.getStatus() == SpotBookingStatus.EXPIREE && booking.getPaymentExpiresAt() != null) {
            spots.lockById(booking.getSpotId());
            boolean free = bookings.blockingReferences(
                            booking.getSpotId(),
                            booking.getStartAt(),
                            booking.getEndAt(),
                            SpotBookingStatus.blockingNames())
                    .isEmpty();
            if (free && subscriptions.spotUsable(booking)) {
                booking.reinstate();
                bookings.flush();
                return PaidOutcome.REINSTATED;
            }
        }
        return PaidOutcome.REFUND_REQUIRED;
    }

    @Override
    public void onFailed(UUID transactionId) {
        SpotBooking booking = bookings.lockById(transactionId).orElseThrow();
        if (booking.getStatus() == SpotBookingStatus.EN_ATTENTE_PAIEMENT) {
            // Le paiement qui a échoué n'a rien à annuler ; un abonnement dont le mois n'est pas payé se termine.
            booking.expire();
            subscriptions.endOf(booking);
        }
    }
}
