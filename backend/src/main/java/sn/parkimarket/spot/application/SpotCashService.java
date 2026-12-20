package sn.parkimarket.spot.application;

import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/** F-PRO-34 pour les places : « Espèces reçues » ; la commission due naît de l'encaissement (8.4). */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotCashService {

    public static final String NOT_COLLECTABLE = "RESERVATION_NOT_COLLECTABLE";

    private final SpotBookingRepository bookings;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final CommissionService commissions;
    private final Clock clock;

    public SpotBooking collect(UUID staffId, UUID bookingId, long amount, PaymentChannel channel) {
        SpotBooking booking = bookings.lockById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        parkings.require(staffId, booking.getParkingId(), true);
        boolean renewalToPay = booking.getStatus() == SpotBookingStatus.EN_ATTENTE_PAIEMENT
                && booking.getSubscriptionId() != null
                && booking.getPaymentMode() != PaymentMode.EN_LIGNE;
        if (booking.getStatus() != SpotBookingStatus.CONFIRMEE
                && booking.getStatus() != SpotBookingStatus.EN_COURS
                && booking.getStatus() != SpotBookingStatus.TERMINEE
                && !renewalToPay) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_COLLECTABLE, "Cette réservation n'attend pas d'encaissement.");
        }
        var payment = payments.collectCash(
                TransactionType.PLACE,
                booking.getId(),
                amount,
                channel == null ? PaymentChannel.ESPECES : channel,
                staffId,
                clock.instant());
        long base;
        long due;
        if (booking.getPaymentMode() == PaymentMode.MIXTE) {
            // La commission porte sur l'acompte et le solde ; l'acompte en couvre d'abord une partie (8.1).
            base = booking.depositPart() + amount;
            boolean released = booking.getEndAt().isBefore(clock.instant());
            due = released
                    ? Math.max(
                            0,
                            CommissionCalculator.commission(base, booking.getCommissionRateBp(), null)
                                    - commissions.retainedFor(booking.getId()))
                    : CommissionCalculator.mixed(base, booking.depositPart(), booking.getCommissionRateBp(), null)
                            .dueByOwner();
        } else {
            base = amount;
            due = CommissionCalculator.commission(amount, booking.getCommissionRateBp(), null);
        }
        commissions.recordDue(
                booking.getParkingId(),
                // Jamais l'appelant : un gestionnaire peut saisir l'encaissement, la dette reste au propriétaire.
                parkings.ownerOf(booking.getParkingId()),
                TransactionType.PLACE.name(),
                booking.getId(),
                payment.getId(),
                base,
                booking.getCommissionRateBp(),
                due);
        if (renewalToPay) {
            booking.markPaid();
        }
        return booking;
    }
}
