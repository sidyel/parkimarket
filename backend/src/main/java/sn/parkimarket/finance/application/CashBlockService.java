package sn.parkimarket.finance.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.finance.domain.CashBlock;
import sn.parkimarket.finance.domain.CashBlock.Reason;
import sn.parkimarket.finance.infrastructure.CashBlockRepository;
import sn.parkimarket.finance.infrastructure.CommissionRepository;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.user.application.UserService;

/**
 * F-ADM-35, 13.2 : le paiement direct (et mixte) est coupé pour un établissement dont la dette de commissions dépasse
 * un plafond ou une ancienneté, jusqu'au règlement. Les réservations en espèces déjà confirmées restent : seules les
 * nouvelles sont refusées. Seuils réglables ({@code finance.cash_debt_max_amount}, {@code finance.cash_debt_max_days}).
 * La décision se recalcule à chaque réservation ; la tâche planifiée et chaque règlement mettent à jour l'état notifié.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CashBlockService {

    private final CommissionRepository commissions;
    private final CashBlockRepository blocks;
    private final ParkingAccess parkings;
    private final SettingService settings;
    private final NotificationService notifications;
    private final UserService users;
    private final ContactChannels contacts;
    private final MessageSource messages;
    private final Clock clock;

    /** Le paiement direct est-il coupé maintenant pour cet établissement ? */
    @Transactional(readOnly = true)
    public boolean isBlocked(UUID parkingId) {
        return reasonFor(parkingId, clock.instant()).isPresent();
    }

    /** Au moins un établissement de ce propriétaire est coupé. */
    @Transactional(readOnly = true)
    public boolean hasBlockedParking(UUID ownerId) {
        return parkings.idsOwnedBy(ownerId).stream().anyMatch(this::isBlocked);
    }

    private Optional<Reason> reasonFor(UUID parkingId, Instant now) {
        long due = commissions.dueForParking(parkingId);
        if (due <= 0) {
            return Optional.empty();
        }
        if (due > settings.getInt("finance.cash_debt_max_amount")) {
            return Optional.of(Reason.MONTANT);
        }
        Instant oldest = commissions.oldestDueForParking(parkingId);
        if (oldest != null
                && !oldest.isAfter(now.minus(Duration.ofDays(settings.getInt("finance.cash_debt_max_days"))))) {
            return Optional.of(Reason.ANCIENNETE);
        }
        return Optional.empty();
    }

    /**
     * Met à jour l'état des établissements qui ont des commissions ouvertes ou qui étaient coupés : prévient le
     * propriétaire d'un nouveau blocage (application, SMS, e-mail) et de sa levée.
     *
     * @return le nombre de changements
     */
    public int refresh() {
        Instant now = clock.instant();
        Set<UUID> concerned = new HashSet<>(commissions.parkingsWithOpenCommissions());
        blocks.findAll().forEach(block -> concerned.add(block.getParkingId()));
        int changes = 0;
        for (UUID parkingId : concerned) {
            Optional<Reason> reason = reasonFor(parkingId, now);
            Optional<CashBlock> known = blocks.findByParkingId(parkingId);
            if (reason.isPresent() && known.isEmpty()) {
                blocks.save(new CashBlock(parkingId, reason.get(), now));
                notifyOwner(parkingId, true, reason.get());
                changes++;
            } else if (reason.isEmpty() && known.isPresent()) {
                blocks.delete(known.get());
                notifyOwner(parkingId, false, null);
                changes++;
            }
        }
        return changes;
    }

    private void notifyOwner(UUID parkingId, boolean blocked, Reason reason) {
        var info = parkings.info(parkingId);
        var owner = users.findById(info.ownerId()).orElseThrow();
        String key = blocked ? "cash.blocked" : "cash.unblocked";
        String detail =
                text(key + ".detail", info.name()) + (reason == null ? "" : " " + text("cash.reason." + reason));
        notifications.send(new Notice(
                owner.getId(),
                blocked ? "CASH_BLOCKED" : "CASH_UNBLOCKED",
                text(key + ".title"),
                detail,
                "/espace/finances",
                contacts.verifiedEmail(owner).orElse(null),
                blocked ? contacts.smsNumber(owner).orElse(null) : null,
                text(key + ".body")));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
