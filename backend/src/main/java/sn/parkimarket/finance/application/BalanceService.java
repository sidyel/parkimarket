package sn.parkimarket.finance.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.finance.domain.CommissionDirection;
import sn.parkimarket.finance.domain.CommissionStatus;
import sn.parkimarket.finance.domain.PayoutStatus;
import sn.parkimarket.finance.infrastructure.CommissionRepository;
import sn.parkimarket.finance.infrastructure.PayoutRepository;

/**
 * Solde d'un propriétaire avec la plateforme (F-PRO-62, F-ADM-32) : ce que la plateforme lui doit (reversements
 * `A_REVERSER`), ce qu'il doit (commissions `DUE_PAR_PROPRIETAIRE` non contestées) et le solde net. Un montant positif
 * en net signifie que la plateforme doit verser.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BalanceService {

    /**
     * @param platformOwes reversements des paiements en ligne
     * @param ownerOwes commissions des paiements directs, hors celles bloquées
     * @param blocked commissions contestées par un client, non réclamées
     * @param oldestDebt plus ancienne commission due, vide s'il n'y en a pas
     */
    public record Balance(long platformOwes, long ownerOwes, long blocked, long net, Instant oldestDebt) {}

    private final PayoutRepository payouts;
    private final CommissionRepository commissions;

    public Balance of(UUID ownerId) {
        long platformOwes = payouts.total(ownerId, PayoutStatus.A_REVERSER);
        long ownerOwes =
                commissions.total(ownerId, CommissionDirection.DUE_PAR_PROPRIETAIRE, CommissionStatus.A_REGLER, false);
        long blocked =
                commissions.total(ownerId, CommissionDirection.DUE_PAR_PROPRIETAIRE, CommissionStatus.A_REGLER, true);
        return new Balance(platformOwes, ownerOwes, blocked, platformOwes - ownerOwes, commissions.oldestDue(ownerId));
    }

    /** F-ADM-32 : les propriétaires qui ont quelque chose d'ouvert. */
    public List<UUID> ownersWithOpenItems() {
        java.util.Set<UUID> owners = new java.util.LinkedHashSet<>(payouts.ownersWithOpenPayouts());
        owners.addAll(commissions.ownersWithOpenCommissions());
        return List.copyOf(owners);
    }

    /** F-ADM-01 : commissions des transactions de la période, hors annulées et hors contestées. */
    public long commissionsEarned(java.time.Instant from, java.time.Instant to) {
        return commissions.sumEarned(from, to);
    }

    /** F-ADM-01 : commissions de paiement direct que les établissements n'ont pas encore réglées. */
    public long unsettledCashCommissions() {
        return commissions.sumUnsettledCash();
    }
}
