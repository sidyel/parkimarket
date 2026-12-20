package sn.parkimarket.finance.application;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.finance.domain.Commission;
import sn.parkimarket.finance.domain.Payout;
import sn.parkimarket.finance.domain.PayoutStatus;
import sn.parkimarket.finance.domain.Settlement;
import sn.parkimarket.finance.domain.SettlementDirection;
import sn.parkimarket.finance.domain.SettlementMethod;
import sn.parkimarket.finance.infrastructure.CommissionRepository;
import sn.parkimarket.finance.infrastructure.PayoutRepository;
import sn.parkimarket.finance.infrastructure.SettlementRepository;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.user.application.UserService;

/**
 * Règlements (F-ADM-33, F-ADM-34). Un règlement solde d'un coup tout ce qui est ouvert pour un propriétaire :
 * reversements `A_REVERSER` et commissions `DUE_PAR_PROPRIETAIRE` non contestées. Le sens et le montant découlent du solde
 * net ; l'administrateur les confirme, le serveur refuse tout écart. Un règlement enregistré ne se modifie jamais.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SettlementService {

    public static final String NOTHING_TO_SETTLE = "NOTHING_TO_SETTLE";
    public static final String SETTLEMENT_MISMATCH = "SETTLEMENT_MISMATCH";
    public static final String NOT_REVERSIBLE = "SETTLEMENT_NOT_REVERSIBLE";

    /** Ce qu'un règlement solderait maintenant. */
    public record Preview(
            UUID ownerId,
            long platformOwes,
            long ownerOwes,
            long net,
            SettlementDirection direction,
            long amount,
            int payouts,
            int commissions) {}

    private final SettlementRepository settlements;
    private final sn.parkimarket.finance.infrastructure.SettlementDetails details;
    private final PayoutRepository payouts;
    private final CommissionRepository commissions;
    private final AuditService audit;
    private final NotificationService notifications;
    private final UserService users;
    private final ContactChannels contacts;
    private final MessageSource messages;
    private final CashBlockService cashBlocks;

    @Transactional(readOnly = true)
    public Preview preview(UUID ownerId) {
        List<Payout> openPayouts = payouts.findByOwnerIdAndStatus(ownerId, PayoutStatus.A_REVERSER);
        List<Commission> openCommissions = commissions.openDue(ownerId);
        long platform = openPayouts.stream().mapToLong(Payout::getAmount).sum();
        long owner = openCommissions.stream().mapToLong(Commission::getAmount).sum();
        long net = platform - owner;
        return new Preview(
                ownerId,
                platform,
                owner,
                net,
                net >= 0 ? SettlementDirection.PLATEFORME_VERSE : SettlementDirection.PROPRIETAIRE_VERSE,
                Math.abs(net),
                openPayouts.size(),
                openCommissions.size());
    }

    /**
     * @param direction sens confirmé par l'administrateur ; @param amount montant confirmé : ils doivent être ceux du
     *     solde net, sinon rien n'est enregistré
     */
    public Settlement record(
            UUID adminId,
            UUID ownerId,
            SettlementDirection direction,
            long amount,
            SettlementMethod method,
            String reference,
            String note,
            String ip) {
        settlements.lockKey("settlement:" + ownerId);
        users.findById(ownerId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        Preview preview = preview(ownerId);
        if (preview.payouts() == 0 && preview.commissions() == 0) {
            throw new ApiException(HttpStatus.CONFLICT, NOTHING_TO_SETTLE, "Rien à régler pour ce propriétaire.");
        }
        if (amount != preview.amount() || (preview.amount() > 0 && direction != preview.direction())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    SETTLEMENT_MISMATCH,
                    "Le sens ou le montant ne correspond pas au solde net : " + preview.direction() + " "
                            + preview.amount() + " FCFA.");
        }
        Settlement settlement = settlements.saveAndFlush(new Settlement(
                ownerId,
                preview.direction(),
                preview.amount(),
                method,
                reference,
                note,
                preview.platformOwes(),
                preview.ownerOwes(),
                null));
        payouts.findByOwnerIdAndStatus(ownerId, PayoutStatus.A_REVERSER).forEach(payout -> {
            payout.settle(settlement.getId());
            details.addLine(
                    settlement.getId(),
                    "REVERSEMENT",
                    payout.getTransactionType(),
                    payout.getTransactionId(),
                    payout.getAmount());
        });
        commissions.openDue(ownerId).forEach(commission -> {
            commission.settle(settlement.getId());
            details.addLine(
                    settlement.getId(),
                    "COMMISSION",
                    commission.getTransactionType(),
                    commission.getTransactionId(),
                    commission.getAmount());
        });
        audit.record(
                "SETTLEMENT_RECORDED",
                "SETTLEMENT",
                settlement.getId(),
                Map.of(),
                Map.of(
                        "ownerId", ownerId.toString(),
                        "direction", settlement.getDirection().name(),
                        "amount", settlement.getAmount(),
                        "method", method.name(),
                        "payouts", preview.payouts(),
                        "commissions", preview.commissions()),
                ip);
        notify(ownerId, "SETTLEMENT_RECORDED", "settlement.recorded", settlement);
        // F-ADM-35 : une dette réglée rétablit le paiement direct.
        cashBlocks.refresh();
        return settlement;
    }

    /**
     * Corrige une erreur : un règlement inverse, de sens opposé et de même montant, qui rouvre ce que le règlement
     * annulé avait soldé. Le règlement d'origine reste inchangé.
     */
    public Settlement reverse(UUID adminId, UUID settlementId, String reason, String ip) {
        Settlement original = settlements
                .findById(settlementId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        settlements.lockKey("settlement:" + original.getOwnerId());
        if (original.getReversesSettlementId() != null || settlements.existsByReversesSettlementId(settlementId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    NOT_REVERSIBLE,
                    "Ce règlement est déjà corrigé, ou est lui-même une correction.");
        }
        Settlement inverse = settlements.saveAndFlush(new Settlement(
                original.getOwnerId(),
                original.getDirection().opposite(),
                original.getAmount(),
                original.getMethod(),
                null,
                reason,
                original.getPlatformOwed(),
                original.getOwnerOwed(),
                original.getId()));
        payouts.findBySettlementId(original.getId()).forEach(Payout::reopen);
        commissions.findBySettlementId(original.getId()).forEach(Commission::reopen);
        audit.record(
                "SETTLEMENT_REVERSED",
                "SETTLEMENT",
                inverse.getId(),
                Map.of("reverses", original.getId().toString()),
                Map.of("amount", inverse.getAmount(), "reason", reason),
                ip);
        notify(original.getOwnerId(), "SETTLEMENT_REVERSED", "settlement.reversed", inverse);
        cashBlocks.refresh();
        return inverse;
    }

    @Transactional(readOnly = true)
    public List<Settlement> of(UUID ownerId) {
        return settlements.findByOwnerIdOrderByCreatedAtDesc(ownerId);
    }

    @Transactional(readOnly = true)
    public boolean isReversed(UUID settlementId) {
        return settlements.existsByReversesSettlementId(settlementId);
    }

    private void notify(UUID ownerId, String type, String key, Settlement settlement) {
        var user = users.findById(ownerId).orElseThrow();
        String amount = NumberFormat.getIntegerInstance(Locale.FRANCE).format(settlement.getAmount()) + " FCFA";
        notifications.send(new Notice(
                user.getId(),
                type,
                text(key + ".title"),
                text(key + ".detail", amount),
                "/espace/finances",
                contacts.verifiedEmail(user).orElse(null),
                null,
                text(key + ".body")));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
