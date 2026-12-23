package sn.parkimarket.spot.application;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.finance.application.PayoutService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.spot.domain.ParkingSpot;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.infrastructure.ParkingSpotRepository;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/**
 * Ce que le temps fait d'une réservation de place : délai de paiement dépassé, période finie, libération des fonds (8.7 :
 * à la fin de la période ; chaque mois payé pour un abonnement).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotLifecycleService {

    private static final int BATCH = 200;
    private static final String TYPE = TransactionType.PLACE.name();

    private final SpotBookingRepository bookings;
    private final SpotSubscriptionEnding ending;
    private final ParkingSpotRepository spots;
    private final PaymentService payments;
    private final PayoutService payouts;
    private final ParkingAccess parkings;
    private final SpotNotices notices;
    private final SpotCashFollowUp followUp;
    private final Clock clock;

    /** Montants du paiement en ligne gardés par l'établissement, avant puis après la commission. */
    record Shares(long keptBase, long commission, long payout) {}

    /** Délai de paiement dépassé ou paiement échoué : la place est libérée ; un abonnement non payé se termine. */
    public void expire(SpotBooking booking) {
        booking.expire();
        payments.cancelPending(TransactionType.PLACE, booking.getId());
        payments.cancelCash(TransactionType.PLACE, booking.getId());
        endSubscriptionOf(booking);
    }

    void endSubscriptionOf(SpotBooking booking) {
        ending.endOf(booking);
    }

    public int expireDue() {
        int done = 0;
        for (SpotBooking due : bookings.expired(clock.instant(), PageRequest.of(0, BATCH))) {
            SpotBooking booking = bookings.lockById(due.getId()).orElseThrow();
            if (booking.getStatus() == SpotBookingStatus.EN_ATTENTE_PAIEMENT) {
                expire(booking);
                done++;
            }
        }
        return done;
    }

    /** Période finie sans entrée : terminée, les fonds sont libérés. */
    public int completeEnded() {
        int done = 0;
        for (SpotBooking ended : bookings.endedUnused(clock.instant(), PageRequest.of(0, BATCH))) {
            SpotBooking booking = bookings.lockById(ended.getId()).orElseThrow();
            if (booking.getStatus() == SpotBookingStatus.CONFIRMEE) {
                booking.completeUnused();
                followUp.completed(booking);
                done++;
            }
        }
        return done;
    }

    /** 8.7 : à la fin de la période, ce que le client a payé en ligne devient un reversement `A_REVERSER`. */
    public int releaseEnded() {
        int done = 0;
        for (SpotBooking ended : bookings.dueForRelease(clock.instant(), PageRequest.of(0, BATCH))) {
            SpotBooking booking = bookings.lockById(ended.getId()).orElseThrow();
            if (!payouts.hasPayouts(booking.getId())) {
                release(booking);
                done++;
            }
        }
        return done;
    }

    public void release(SpotBooking booking) {
        var money = payments.onlineMoney(TransactionType.PLACE, booking.getId());
        if (money.paid() <= 0 || money.paid() - money.refunded() <= 0) {
            return;
        }
        Shares shares = shares(booking, money);
        payouts.releaseUpTo(
                booking.getParkingId(),
                parkings.ownerOf(booking.getParkingId()),
                TYPE,
                booking.getId(),
                shares.payout(),
                shares.commission(),
                shares.keptBase(),
                booking.getCommissionRateBp());
    }

    /** F-CLI-41, 8.7 : l'état des fonds que le client voit sur sa réservation. */
    @Transactional(readOnly = true)
    public String fundsState(SpotBooking booking) {
        var money = payments.onlineMoney(TransactionType.PLACE, booking.getId());
        if (money.paid() <= 0) {
            return null;
        }
        if (money.refunded() >= money.paid()) {
            return "REMBOURSES";
        }
        return payouts.hasPayouts(booking.getId()) ? "LIBERES" : "BLOQUES";
    }

    /** Calcul pur des parts, d'après les sommes payées et rendues (comme pour une location, RG-21, 8.3). */
    Shares shares(SpotBooking booking, PaymentService.OnlineMoney money) {
        long kept = money.paid() - money.refunded();
        if (booking.getPaymentMode() == PaymentMode.MIXTE) {
            long keptDeposit = booking.depositPart() * kept / money.paid();
            long total = keptDeposit + money.cashReceived();
            long commission = CommissionCalculator.commission(total, booking.getCommissionRateBp(), null);
            long retained = Math.min(keptDeposit, commission);
            return new Shares(total, retained, keptDeposit - retained);
        }
        long keptBase = booking.commissionBase() * kept / money.paid();
        long commission = CommissionCalculator.commission(keptBase, booking.getCommissionRateBp(), null);
        return new Shares(keptBase, commission, keptBase - commission);
    }

    Instant now() {
        return clock.instant();
    }

    ParkingSpot spot(UUID spotId) {
        return spots.findById(spotId).orElseThrow();
    }
}
