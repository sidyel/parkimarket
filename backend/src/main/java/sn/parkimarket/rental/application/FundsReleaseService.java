package sn.parkimarket.rental.application;

import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
    private final sn.parkimarket.finance.application.CommissionService commissions;
    private final sn.parkimarket.parking.application.ParkingAccess parkings;
    private final ReservationDeadlines deadlines;
    private final Clock clock;

    /** Montants du paiement en ligne gardés par l'établissement, avant puis après la commission. */
    record Shares(long keptBase, long commission, long payout) {}

    /**
     * @param percent part libérée, 100 pour le solde final
     */
    public void release(Reservation reservation, int percent) {
        if (reservation.getStatus() == ReservationStatus.EN_LITIGE) {
            return; // F-CLI-54 : rien ne part tant que l'administrateur n'a pas décidé
        }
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

    /**
     * F-ADM-40 : ce que l'établissement a déjà reçu en trop, après un remboursement décidé par un litige. Le reste de la
     * décision est une dette, déduite au règlement suivant.
     */
    @Transactional(readOnly = true)
    public long overpaid(Reservation reservation) {
        var money = payments.onlineMoney(TransactionType.LOCATION, reservation.getId());
        long target = money.paid() - money.refunded() <= 0
                ? 0
                : shares(reservation, money).payout();
        return Math.max(0, payouts.totalFor(java.util.List.of(reservation.getId())) - target);
    }

    /**
     * RG-21 : après un remboursement, la commission retenue est ramenée à celle que l'établissement doit sur ce qu'il
     * garde. Retourne la différence, un crédit de l'établissement.
     */
    public long recalculateRetained(Reservation reservation) {
        var money = payments.onlineMoney(TransactionType.LOCATION, reservation.getId());
        long target = money.paid() - money.refunded() <= 0
                ? 0
                : shares(reservation, money).commission();
        return commissions.reduceRetainedTo(
                reservation.getParkingId(),
                owner(reservation),
                TransactionType.LOCATION.name(),
                reservation.getId(),
                reservation.getCommissionRateBp(),
                target);
    }

    /**
     * RG-21 : les sommes reçues ont changé après la libération (un solde jugé non reçu). Quand tous les fonds sont déjà
     * libérés, la commission retenue et le reversement sont recalculés ; sinon la libération à venir s'en charge.
     */
    public void rebalance(Reservation reservation) {
        if (reservation.getStatus() == ReservationStatus.TERMINEE && payouts.hasPayouts(reservation.getId())) {
            recalculateRetained(reservation);
            release(reservation, 100);
        }
    }

    /** Calcul pur des parts, d'après les sommes payées et rendues. */
    Shares shares(Reservation reservation, PaymentService.OnlineMoney money) {
        long kept = money.paid() - money.refunded();
        boolean onlineSupplement = reservation.getPaymentMode() == PaymentMode.ESPECES && money.paid() > 0;
        if (reservation.getPaymentMode() == PaymentMode.MIXTE || onlineSupplement) {
            // 8.3 : la commission, calculée sur le total, est retenue d'abord sur l'acompte. Une location payée en
            // direct
            // dont le supplément de prolongation a été payé en ligne (F-CLI-27) suit la même règle : ce supplément est
            // l'acompte.
            long keptDeposit = onlineSupplement ? kept : reservation.depositPart() * kept / money.paid();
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
        if (reservation.getStatus() == ReservationStatus.EN_LITIGE) {
            // F-CLI-54 : le retour et son constat sont enregistrés, les fonds attendent la décision.
            reservation.returnDuringDispute(clock.instant());
            return;
        }
        reservation.complete(clock.instant(), automatic);
        deadlines.completed(reservation, clock.instant());
        release(reservation, 100);
    }

    /** 9.6 : l'administrateur juge qu'une location restée confirmée après sa fin a eu lieu : terminée, fonds libérés. */
    void completeHeld(Reservation reservation) {
        reservation.completeByAdmin(clock.instant());
        deadlines.completed(reservation, clock.instant());
        release(reservation, 100);
    }

    /** Longue location : la moitié des fonds, 24 h après « Véhicule remis » (réglable). */
    public int releaseFirstHalves() {
        int done = 0;
        for (Reservation due : reservations.dueForFirstRelease(clock.instant(), PageRequest.of(0, BATCH))) {
            Reservation reservation = reservations.lockById(due.getId()).orElseThrow();
            if (reservation.getStatus() != ReservationStatus.EN_COURS || reservation.getFirstReleaseAt() == null) {
                continue;
            }
            if (!payouts.hasPayouts(reservation.getId())) {
                release(reservation, reservation.getFirstReleasePercent());
                done++;
            }
            reservation.firstReleaseDone();
        }
        return done;
    }

    /** 48 h (réglable) après la fin prévue sans « Véhicule rendu » : fonds libérés, location terminée. */
    public int releaseOverdue() {
        int done = 0;
        for (Reservation due : reservations.dueForAutoRelease(clock.instant(), PageRequest.of(0, BATCH))) {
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
