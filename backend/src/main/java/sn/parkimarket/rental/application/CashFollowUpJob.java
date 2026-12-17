package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Lit les heures limites enregistrées sur les réservations (8.4, 8.5). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class CashFollowUpJob {

    private final CashFollowUpService followUp;

    @Scheduled(fixedDelayString = "${app.jobs.cash-confirmation-delay:PT15M}", initialDelayString = "PT1M")
    @SchedulerLock(name = "cash-client-confirmation", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void confirmSilentClients() {
        followUp.confirmSilentClients();
    }

    @Scheduled(fixedDelayString = "${app.jobs.uncollected-delay:PT15M}", initialDelayString = "PT2M")
    @SchedulerLock(name = "rental-uncollected", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void alertUncollected() {
        followUp.alertUncollected();
    }
}
