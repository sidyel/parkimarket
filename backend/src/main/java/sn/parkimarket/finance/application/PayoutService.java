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
