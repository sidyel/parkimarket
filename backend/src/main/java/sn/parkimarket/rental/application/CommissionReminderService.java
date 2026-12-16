package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.finance.domain.Commission;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/**
 * 13.2 : relance une seule fois l'établissement dont une commission espèces reste due depuis plus de N jours. Le
 * blocage des espèces n'est pas décidé ici : ses seuils restent à fixer (questions ouvertes).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CommissionReminderService {

    private static final int BATCH = 100;

    private final CommissionService commissions;
    private final ReservationRepository reservations;
    private final ReservationNotices notices;
    private final SettingService settings;
    private final Clock clock;

    /** @return le nombre de relances envoyées */
    public int remind() {
        Instant now = clock.instant();
        Instant cutoff = now.minus(Duration.ofDays(settings.getInt("finance.cash_debt_reminder_days")));
        int sent = 0;
        for (Commission commission : commissions.remindable(cutoff, BATCH)) {
            commission.reminded(now);
            var reservation = reservations.findById(commission.getTransactionId());
            if (reservation.isPresent()) {
                notices.commissionReminder(reservation.get(), commission.getAmount());
                sent++;
            }
        }
        return sent;
    }
}
