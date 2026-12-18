package sn.parkimarket.sale.application;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.finance.application.PayoutService;
import sn.parkimarket.finance.domain.CommissionCalculator;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.sale.domain.PurchaseHold;
import sn.parkimarket.sale.domain.PurchaseStatus;

/**
 * 8.7 pour une vente : les sommes payées en ligne restent bloquées jusqu'à la remise du véhicule (ou, après un
 * désistement, jusqu'à la fin du délai de contestation), puis la plateforme garde sa commission et reverse le reste. La
 * commission, calculée sur le prix final (plafonnée, RG-33) ou sur l'acompte conservé, est retenue d'abord sur ce qui
 * est payé en ligne (8.3, vente de référence 8 000 000 FCFA avec 500 000 FCFA d'acompte).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SaleFunds {

    private final PaymentService payments;
    private final PayoutService payouts;
    private final ParkingAccess parkings;
    private final Clock clock;

    /** Ce que la plateforme garde, et ce qu'elle reverse, sur le montant payé en ligne. */
    public record Shares(long kept, long base, long commission, long retained, long payout) {}

    @Transactional(readOnly = true)
    public Shares shares(PurchaseHold hold) {
        var money = payments.onlineMoney(TransactionType.VENTE, hold.getId());
        long kept = Math.max(0, money.paid() - money.refunded());
        long base = hold.getStatus() == PurchaseStatus.CONCLUE ? hold.getFinalPrice() : kept;
        long commission = CommissionCalculator.commission(base, hold.getCommissionRateBp(), hold.getCommissionCap());
        long retained = Math.min(kept, commission);
        return new Shares(kept, base, commission, retained, kept - retained);
    }

    /** Commission que l'établissement doit encore à la plateforme, à régler quand il encaisse le solde. */
    @Transactional(readOnly = true)
    public long dueByOwner(PurchaseHold hold) {
        Shares shares = shares(hold);
        return shares.commission() - shares.retained();
    }

    /** Libère tout : la part de l'établissement est à reverser, la commission est retenue. */
    public void release(PurchaseHold hold) {
        Shares shares = shares(hold);
        if (shares.kept() <= 0) {
            hold.fundsReleased(clock.instant());
            return;
        }
        payouts.releaseUpTo(
                hold.getParkingId(),
                parkings.ownerOf(hold.getParkingId()),
                TransactionType.VENTE.name(),
                hold.getId(),
                shares.payout(),
                shares.retained(),
                shares.base(),
                hold.getCommissionRateBp());
        hold.fundsReleased(clock.instant());
    }

    /** F-CLI-35 : l'état des fonds que le client voit sur son achat. */
    @Transactional(readOnly = true)
    public String state(PurchaseHold hold) {
        var money = payments.onlineMoney(TransactionType.VENTE, hold.getId());
        if (money.paid() <= 0) {
            return null;
        }
        if (money.refunded() >= money.paid()) {
            return "REMBOURSES";
        }
        return hold.getFundsReleasedAt() != null ? "LIBERES" : "BLOQUES";
    }
}
