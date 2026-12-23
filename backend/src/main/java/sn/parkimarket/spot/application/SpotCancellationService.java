package sn.parkimarket.spot.application;

import java.time.Clock;
import java.time.Instant;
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
 * F-CLI-41, F-CLI-42, RG-21, RG-22 : annulation d'une réservation de place avant son début.
 *
 * <ul>
 *   <li>Par le client : à l'heure et au jour, 100 % jusqu'au début ; au mois (renouvellements compris), le barème
 *       SOUPLE des réglages (100 % jusqu'à 24 h avant, puis 50 %). Pas encore payée : sans frais. Le pourcentage
 *       s'applique à ce qui a été payé en ligne (l'acompte en mode mixte) ; rien n'est dû pour une somme non
 *       encaissée (RG-22).
 *   <li>La commission suit le montant non remboursé (RG-21) : la part gardée est libérée à l'établissement, moins la
 *       commission calculée sur elle au taux figé.
 *   <li>Le montant est toujours recalculé côté serveur ; l'écran envoie celui qu'il affiche, et un écart refuse
 *       l'annulation (409 `REFUND_CHANGED`).
 *   <li>Après un encaissement direct, seul l'établissement peut annuler et il rend les espèces (RG-21) ; il rembourse
 *       alors toujours 100 %.
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotCancellationService {

    public static final String CANCEL_AFTER_COLLECTION = "CANCEL_AFTER_COLLECTION";
    public static final String CANCEL_TOO_LATE = "CANCEL_TOO_LATE";
    public static final String REFUND_CHANGED = "REFUND_CHANGED";

    /**
     * @param refundPercent part des sommes payées en ligne qui sera remboursée
     * @param refundAmount montant rendu au client
     * @param keptAmount montant payé en ligne que l'établissement garde (la commission est calculée dessus)
     * @param fullRefundUntil dernier instant du remboursement « avant » (place au mois), sinon vide
     */
    public record Quote(int refundPercent, long refundAmount, long keptAmount, Instant fullRefundUntil) {}

    private final SpotBookingRepository bookings;
    private final ParkingAccess parkings;
    private final PaymentService payments;
    private final CommissionService commissions;
    private final SpotLifecycleService lifecycle;
    private final SpotCancellationTerms terms;
    private final SpotNotices notices;
    private final Clock clock;

    /** Ce que le client récupérerait s'il annulait maintenant (sans rien changer). */
    @Transactional(readOnly = true)
    public Quote quote(UUID clientId, UUID bookingId) {
        return quoteOf(clientBooking(clientId, bookingId, false));
    }

    public SpotBooking cancelByClient(UUID clientId, UUID bookingId, long expectedRefundAmount) {
        SpotBooking booking = clientBooking(clientId, bookingId, true);
        requireCancellable(booking);
        if (payments.hasCollectedCash(TransactionType.PLACE, booking.getId())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    CANCEL_AFTER_COLLECTION,
                    "Les espèces sont déjà encaissées : demandez l'annulation à l'établissement.");
        }
        Quote quote = quoteOf(booking);
        if (quote.refundAmount() != expectedRefundAmount) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    REFUND_CHANGED,
                    "Le montant remboursé a changé : vérifiez le nouveau montant avant d'annuler.");
        }
        booking.cancelByClient(clock.instant());
        payments.cancelTransaction(
                TransactionType.PLACE, booking.getId(), quote.refundPercent(), RefundReason.CANCELLED_BY_CLIENT);
        if (quote.keptAmount() > 0) {
            lifecycle.release(booking); // RG-21 : la part gardée est reversée, commission sur elle seule
        }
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

    private Quote quoteOf(SpotBooking booking) {
        requireCancellable(booking);
        var scale = terms.of(booking);
        int percent = booking.getStatus() == SpotBookingStatus.CONFIRMEE && scale != null
                ? scale.refundPercent(booking.getStartAt(), clock.instant())
                : 100; // pas encore payée, ou à l'heure ou au jour : sans frais jusqu'au début
        long paid = payments.onlineMoney(TransactionType.PLACE, booking.getId()).paid();
        long refund = payments.refundable(TransactionType.PLACE, booking.getId(), percent);
        return new Quote(
                percent,
                refund,
                Math.max(0, paid - refund),
                scale == null ? null : scale.fullRefundUntil(booking.getStartAt()));
    }

    private SpotBooking clientBooking(UUID clientId, UUID bookingId, boolean lock) {
        var found = lock ? bookings.lockById(bookingId) : bookings.findById(bookingId);
        return found.filter(booking -> booking.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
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
