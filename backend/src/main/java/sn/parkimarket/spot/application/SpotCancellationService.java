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
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.RefundReason;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/**
 * Annulation d'une réservation de place avant son début : remboursement à 100 % de ce qui a été payé en ligne (choix par
 * défaut, à confirmer). Après un encaissement direct, seul l'établissement peut annuler et il rend les espèces (RG-21).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotCancellationService {

    public static final String CANCEL_AFTER_COLLECTION = "CANCEL_AFTER_COLLECTION";
    public static final String CANCEL_TOO_LATE = "CANCEL_TOO_LATE";

    private final SpotBookingRepository bookings;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final CommissionService commissions;
    private final SpotLifecycleService lifecycle;
    private final SpotNotices notices;
    private final Clock clock;

    public SpotBooking cancelByClient(UUID clientId, UUID bookingId) {
        SpotBooking booking = lock(bookingId);
        if (!booking.getClientId().equals(clientId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
        }
        requireCancellable(booking);
        if (payments.hasCollectedCash(TransactionType.PLACE, booking.getId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    CANCEL_AFTER_COLLECTION,
                    "Les espèces sont déjà encaissées : demandez l'annulation à l'établissement.");
        }
        booking.cancelByClient(clock.instant());
        payments.cancelTransaction(TransactionType.PLACE, booking.getId(), 100, RefundReason.CANCELLED_BY_CLIENT);
        lifecycle.endSubscriptionOf(booking);
        notices.cancelled(booking);
        return booking;
    }

    public SpotBooking cancelByParking(UUID staffId, UUID bookingId) {
        SpotBooking booking = lock(bookingId);
        parkings.require(staffId, booking.getParkingId(), true);
        requireCancellable(booking);
        booking.cancelByParking(clock.instant());
        payments.cancelTransaction(TransactionType.PLACE, booking.getId(), 100, RefundReason.CANCELLED_BY_PARKING);
        for (var returned : payments.returnCollectedCash(TransactionType.PLACE, booking.getId(), clock.instant())) {
            commissions.cancelOrCredit(returned.paymentId());
            notices.cashToReturn(booking, returned.amount());
        }
        lifecycle.endSubscriptionOf(booking);
        notices.cancelled(booking);
        return booking;
    }

    private SpotBooking lock(UUID bookingId) {
        return bookings.lockById(bookingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    private void requireCancellable(SpotBooking booking) {
        boolean open = booking.getStatus() == SpotBookingStatus.EN_ATTENTE_PAIEMENT
                || booking.getStatus() == SpotBookingStatus.CONFIRMEE;
        if (!open || !booking.getStartAt().isAfter(clock.instant())) {
            throw new ApiException(
                    HttpStatus.CONFLICT, CANCEL_TOO_LATE, "Cette réservation ne peut plus être annulée.");
        }
    }
}
