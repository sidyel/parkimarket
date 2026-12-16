package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.finance.application.PayoutService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/**
 * Libération des fonds d'une location (8.7). Les fonds payés en ligne et non remboursés deviennent un reversement
 * `A_REVERSER` moins la commission retenue, calculée sur ce que l'établissement garde (RG-21). Le calcul donne des
 * totaux cibles : il peut être refait (jobs, retour) sans rien doubler.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class FundsReleaseService {

    private static final int BATCH = 200;

    private final ReservationRepository reservations;
    private final PaymentService payments;
    private final PayoutService payouts;
    private final sn.parkimarket.parking.application.ParkingAccess parkings;
    private final SettingService settings;
    private final Clock clock;

    /** Montants du paiement en ligne gardés par l'établissement, avant puis après la commission. */
    record Shares(long keptBase, long commission, long payout) {}

    /**
     * @param percent part libérée, 100 pour le solde final
     */
    public void release(Reservation reservation, int percent) {
        var money = payments.onlineMoney(TransactionType.LOCATION, reservation.getId());
        if (money.paid() <= 0 || money.paid() - money.refunded() <= 0) {
            return; // rien n'a été payé en ligne, ou tout a été rendu
        }
        Shares shares = shares(reservation, money);
        long payoutTarget = shares.payout() * percent / 100;
        long retainedTarget = shares.commission() * percent / 100;
        payouts.releaseUpTo(
                reservation.getParkingId(),
                owner(reservation),
                TransactionType.LOCATION.name(),
                reservation.getId(),
                payoutTarget,
                retainedTarget,
                shares.keptBase(),
                reservation.getCommissionRateBp());
    }

    /** F-CLI-25, 8.7 : l'état des fonds que le client voit sur sa réservation. */
    @Transactional(readOnly = true)
    public String fundsState(Reservation reservation) {
        var money = payments.onlineMoney(TransactionType.LOCATION, reservation.getId());
        if (money.paid() <= 0) {
            return null;
        }
        if (money.refunded() >= money.paid()) {
            return "REMBOURSES";
        }
        return payouts.hasPayouts(reservation.getId()) ? "LIBERES" : "BLOQUES";
    }

    /** Calcul pur des parts, d'après les sommes payées et rendues. */
    Shares shares(Reservation reservation, PaymentService.OnlineMoney money) {
        long kept = money.paid() - money.refunded();
        if (reservation.getPaymentMode() == PaymentMode.MIXTE) {
            // 8.3 : la commission, calculée sur le total, est retenue d'abord sur l'acompte.
            long keptDeposit = reservation.depositPart() * kept / money.paid();
            long total = keptDeposit + money.cashReceived();
            long commission = CommissionCalculator.commission(total, reservation.getCommissionRateBp(), null);
            long retained = Math.min(keptDeposit, commission);
            return new Shares(total, retained, keptDeposit - retained);
        }
        long keptBase = reservation.commissionBase() * kept / money.paid();
        long commission = CommissionCalculator.commission(keptBase, reservation.getCommissionRateBp(), null);
        return new Shares(keptBase, commission, keptBase - commission);
    }

    /** « Véhicule rendu » ou délai dépassé : tout le reste est libéré et la location est terminée. */
    public void complete(Reservation reservation, boolean automatic) {
        reservation.complete(clock.instant(), automatic);
        release(reservation, 100);
    }

    /** Longue location : la moitié des fonds, 24 h après « Véhicule remis » (réglable). */
    public int releaseFirstHalves() {
        var cutoff =
                clock.instant().minus(Duration.ofHours(settings.getInt("payment.long_rental_first_release_hours")));
        int percent = settings.getInt("payment.long_rental_first_release_percent");
        int done = 0;
        for (Reservation due : reservations.dueForFirstRelease(
                cutoff, settings.getInt("payment.long_rental_days"), PageRequest.of(0, BATCH))) {
            if (!payouts.hasPayouts(due.getId())) {
                release(due, percent);
                done++;
            }
        }
        return done;
    }

    /** 48 h (réglable) après la fin prévue sans « Véhicule rendu » : fonds libérés, location terminée. */
    public int releaseOverdue() {
        var cutoff = clock.instant().minus(Duration.ofHours(settings.getInt("payment.auto_release_hours")));
        int done = 0;
        for (Reservation due : reservations.dueForAutoRelease(cutoff, PageRequest.of(0, BATCH))) {
            Reservation reservation = reservations.lockById(due.getId()).orElseThrow();
            if (reservation.getStatus() == ReservationStatus.EN_COURS) {
                complete(reservation, true);
                done++;
            }
        }
        return done;
    }

    private UUID owner(Reservation reservation) {
        return parkings.ownerOf(reservation.getParkingId());
    }
}
