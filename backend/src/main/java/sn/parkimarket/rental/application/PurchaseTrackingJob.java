package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** MKT-10 : envoi des achats confirmés à l'API Conversions. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class PurchaseTrackingJob {

    private final PurchaseTrackingService tracking;

    @Scheduled(fixedDelayString = "${app.jobs.purchase-tracking-delay:PT5M}", initialDelayString = "PT2M")
    @SchedulerLock(name = "purchase-tracking", lockAtMostFor = "PT4M", lockAtLeastFor = "PT20S")
    void run() {
        tracking.sendPending();
    }
}
