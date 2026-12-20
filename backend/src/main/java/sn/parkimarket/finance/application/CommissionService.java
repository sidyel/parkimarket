package sn.parkimarket.finance.application;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.finance.domain.Commission;
import sn.parkimarket.finance.domain.CommissionDirection;
import sn.parkimarket.finance.domain.CommissionStatus;
import sn.parkimarket.finance.infrastructure.CommissionRepository;

/**
 * Commissions (8.2, 8.4). Un taux et un montant, une fois enregistrés, ne changent plus : un changement de taux
 * de l'administrateur ne touche aucune commission existante.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CommissionService {

    /** @param due ce que l'établissement doit à la plateforme ; @param blocked contesté par un client, non réclamé */
    public record Balance(long due, long blocked) {}

    /** Ce que la plateforme a déjà retenu sur les fonds de cette transaction (8.7). */
    @Transactional(readOnly = true)
    public long retainedFor(java.util.UUID transactionId) {
        return commissions.totalRetained(transactionId);
    }

    private final CommissionRepository commissions;
    private final Clock clock;

    /**
     * Commission due à l'encaissement d'un paiement direct. Rien n'est créé pour un montant nul, ni deux fois pour le
     * même paiement.
     */
    public void recordDue(
            UUID parkingId,
            UUID ownerId,
            String transactionType,
            UUID transactionId,
            UUID paymentId,
            long baseAmount,
            int rateBp,
            long amount) {
        if (amount <= 0
                || !commissions
                        .findByPaymentIdAndStatus(paymentId, CommissionStatus.A_REGLER)
                        .isEmpty()) {
            return;
        }
        commissions.save(new Commission(
                parkingId,
                ownerId,
                transactionType,
                transactionId,
                paymentId,
                baseAmount,
                rateBp,
                amount,
                CommissionDirection.DUE_PAR_PROPRIETAIRE));
    }

    /** F-ADM-40 : montant décidé par un litige et déjà reversé, dû par l'établissement au règlement suivant. */
    public void recordDebt(UUID parkingId, UUID ownerId, UUID reservationId, long amount) {
        if (amount > 0) {
            commissions.save(Commission.debt(parkingId, ownerId, "LOCATION", reservationId, amount));
        }
    }

    /** RG-21 : ramène la commission retenue sur une transaction à {@code target} ; retourne la différence rendue. */
    public long reduceRetainedTo(
            UUID parkingId, UUID ownerId, String transactionType, UUID transactionId, int rateBp, long target) {
        long reduction = commissions.totalRetained(transactionId) - Math.max(0, target);
        if (reduction <= 0) {
            return 0;
        }
        commissions.save(Commission.adjustment(parkingId, ownerId, transactionType, transactionId, rateBp, reduction));
        return reduction;
    }

    /** Le client conteste l'encaissement : la commission n'est plus réclamée en attendant le traitement. */
    /** 13.2 : commissions dues à relancer (J+7, réglable). */
    @Transactional(readOnly = true)
    public List<Commission> remindable(Instant cutoff, int max) {
        return commissions.dueForReminder(cutoff, org.springframework.data.domain.PageRequest.of(0, max));
    }

    public void block(UUID paymentId, String reason) {
        commissions
                .findByPaymentIdAndStatus(paymentId, CommissionStatus.A_REGLER)
                .forEach(commission -> commission.block(reason, clock.instant()));
    }

    /** 8.4 : encaissement confirmé par l'administrateur après contestation. */
    public void unblock(UUID paymentId) {
        commissions.findByPaymentIdAndStatus(paymentId, CommissionStatus.A_REGLER).stream()
                .filter(Commission::isBlocked)
                .forEach(Commission::unblock);
    }

    /**
     * RG-21 : l'encaissement est rendu au client. Une commission encore à régler est annulée ; une commission déjà
     * réglée devient un crédit de l'établissement au règlement suivant. Retourne le crédit créé.
     */
    public long cancelOrCredit(UUID paymentId) {
        long credit = 0;
        for (Commission commission : commissions.findByPaymentIdAndStatus(paymentId, CommissionStatus.REGLEE)) {
            commissions.save(Commission.credit(
                    commission.getParkingId(),
                    commission.getOwnerId(),
                    commission.getTransactionType(),
                    commission.getTransactionId(),
                    commission.getAmount()));
            credit += commission.getAmount();
        }
        commissions
                .findByPaymentIdAndStatus(paymentId, CommissionStatus.A_REGLER)
                .forEach(Commission::cancel);
        return credit;
    }

    /** 8.4 : encaissement jugé non reçu. Refusé si la commission a déjà été soldée par un règlement. */
    public void cancel(UUID paymentId) {
        if (!commissions
                .findByPaymentIdAndStatus(paymentId, CommissionStatus.REGLEE)
                .isEmpty()) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "COMMISSION_ALREADY_SETTLED",
                    "Cette commission est déjà réglée : corrigez d'abord le règlement.");
        }
        commissions
                .findByPaymentIdAndStatus(paymentId, CommissionStatus.A_REGLER)
                .forEach(Commission::cancel);
    }

    /** « Vous devez X FCFA » : commissions dues et non contestées, puis celles qui sont bloquées. */
    @Transactional(readOnly = true)
    public Balance dueByOwner(UUID ownerId) {
        return new Balance(
                commissions.total(ownerId, CommissionDirection.DUE_PAR_PROPRIETAIRE, CommissionStatus.A_REGLER, false),
                commissions.total(ownerId, CommissionDirection.DUE_PAR_PROPRIETAIRE, CommissionStatus.A_REGLER, true));
    }
}
