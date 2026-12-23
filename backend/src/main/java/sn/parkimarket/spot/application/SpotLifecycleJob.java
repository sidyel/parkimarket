package sn.parkimarket.spot.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Places : délais de paiement, fins de période, libération des fonds et renouvellements d'abonnements (8.7, F-CLI-42). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class SpotLifecycleJob {

    private final SpotLifecycleService lifecycle;
    private final SpotSubscriptionService subscriptions;
    private final SpotCashFollowUp followUp;

    @Scheduled(fixedDelayString = "${app.jobs.spots-delay:PT5M}", initialDelayString = "PT2M")
    @SchedulerLock(name = "spot-lifecycle", lockAtMostFor = "PT20M", lockAtLeastFor = "PT20S")
    void run() {
        lifecycle.expireDue();
        lifecycle.completeEnded();
        lifecycle.releaseEnded();
        followUp.alertUncollected();
        subscriptions.renewDue();
    }
}
