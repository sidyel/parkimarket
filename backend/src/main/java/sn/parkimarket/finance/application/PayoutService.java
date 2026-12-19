package sn.parkimarket.finance.application;

import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.finance.domain.Commission;
import sn.parkimarket.finance.domain.Payout;
import sn.parkimarket.finance.domain.PayoutAccount;
import sn.parkimarket.finance.domain.PayoutStatus;
import sn.parkimarket.finance.infrastructure.CommissionRepository;
import sn.parkimarket.finance.infrastructure.PayoutAccountRepository;
import sn.parkimarket.finance.infrastructure.PayoutRepository;

/**
 * Libération des fonds (8.7) : crée le reversement dû à l'établissement et la commission retenue. On donne les totaux
 * cibles ; seule la différence avec ce qui est déjà libéré est écrite, donc rappeler le service ne double rien.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PayoutService {

    public static final String METHOD_WAVE = "WAVE";

    private final PayoutRepository payouts;
    private final CommissionRepository commissions;
    private final PayoutAccountRepository accounts;
    private final AdminAlertService alerts;
    private final Clock clock;

    /**
     * @param payoutTarget total à reverser pour cette transaction une fois la libération faite
     * @param retainedTarget total de commission retenu par la plateforme une fois la libération faite
     * @param base montant sur lequel la commission est calculée (informatif)
     */
    public void releaseUpTo(
            UUID parkingId,
            UUID ownerId,
            String transactionType,
            UUID transactionId,
            long payoutTarget,
            long retainedTarget,
            long base,
            int rateBp) {
        long payoutDelta = payoutTarget - payouts.totalFor(transactionId);
        if (payoutDelta > 0) {
            payouts.save(new Payout(parkingId, ownerId, transactionType, transactionId, payoutDelta, clock.instant()));
            if (accounts.findByOwnerId(ownerId).isEmpty()) {
                // Jamais bloquant : l'administrateur est seulement alerté qu'il manque les coordonnées (F-PRO-06).
                alerts.open(
                        "PAYOUT_DETAILS_MISSING",
                        "USER",
                        ownerId,
                        parkingId,
                        "Des fonds sont à reverser à un établissement sans coordonnées de reversement");
            }
        }
        long retainedDelta = retainedTarget - commissions.totalRetained(transactionId);
        if (retainedDelta > 0) {
            commissions.save(Commission.retained(
                    parkingId, ownerId, transactionType, transactionId, base, rateBp, retainedDelta));
        }
    }

    /** F-CLI-54 : les reversements pas encore réglés de ces transactions sont suspendus ; retourne le montant bloqué. */
    public long block(java.util.Collection<UUID> transactionIds) {
        long blocked = 0;
        for (Payout payout : payouts.findByTransactionIdInAndStatus(transactionIds, PayoutStatus.A_REVERSER)) {
            payout.block();
            blocked += payout.getAmount();
        }
        return blocked;
    }

    /** Montant suspendu par un litige. */
    @Transactional(readOnly = true)
    public long blocked(java.util.Collection<UUID> transactionIds) {
        return payouts.findByTransactionIdInAndStatus(transactionIds, PayoutStatus.BLOQUE).stream()
                .mapToLong(Payout::getAmount)
                .sum();
    }

    /** Fin du litige : ce qui reste suspendu redevient dû à l'établissement. */
    public void unblock(java.util.Collection<UUID> transactionIds) {
        payouts.findByTransactionIdInAndStatus(transactionIds, PayoutStatus.BLOQUE)
                .forEach(Payout::unblock);
    }

    /** La décision retire jusqu'à {@code wanted} des reversements suspendus ; retourne ce qui a été retiré. */
    public long deductBlocked(java.util.Collection<UUID> transactionIds, long wanted) {
        long left = wanted;
        for (Payout payout : payouts.findByTransactionIdInAndStatus(transactionIds, PayoutStatus.BLOQUE)) {
            left -= payout.deduct(left);
        }
        return wanted - left;
    }

    /** Ce qui a déjà été versé ou est dû pour ces transactions, litige ou non. */
    @Transactional(readOnly = true)
    public long totalFor(java.util.Collection<UUID> transactionIds) {
        return transactionIds.stream().mapToLong(payouts::totalFor).sum();
    }

    @Transactional(readOnly = true)
    public boolean hasPayouts(UUID transactionId) {
        return payouts.totalFor(transactionId) > 0;
    }

    @Transactional(readOnly = true)
    public Optional<PayoutAccount> account(UUID ownerId) {
        return accounts.findByOwnerId(ownerId);
    }

    public PayoutAccount saveAccount(UUID ownerId, String method, String account, String holderName) {
        PayoutAccount existing = accounts.findByOwnerId(ownerId).orElse(null);
        if (existing == null) {
            alerts.resolve("PAYOUT_DETAILS_MISSING", ownerId);
            return accounts.save(new PayoutAccount(ownerId, method, account, holderName));
        }
        existing.change(method, account, holderName);
        return existing;
    }
}
