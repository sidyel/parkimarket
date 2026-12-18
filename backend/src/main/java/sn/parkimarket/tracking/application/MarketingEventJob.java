package sn.parkimarket.tracking.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** MKT-10 : envoi des événements AddToWishlist et Lead à l'API Conversions. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class MarketingEventJob {

    private final MarketingEventService events;

    @Scheduled(fixedDelayString = "${app.jobs.purchase-tracking-delay:PT5M}", initialDelayString = "PT2M")
    @SchedulerLock(name = "marketing-events", lockAtMostFor = "PT4M", lockAtLeastFor = "PT20S")
    void run() {
        events.sendPending();
    }
}
