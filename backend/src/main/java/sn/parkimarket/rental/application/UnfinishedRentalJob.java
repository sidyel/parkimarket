package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 9.6 : alerte « À traiter » pour les locations restées confirmées après leur fin prévue. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class UnfinishedRentalJob {

    private final UnfinishedRentalService unfinished;

    @Scheduled(fixedDelayString = "${app.jobs.unfinished-delay:PT30M}", initialDelayString = "PT4M")
    @SchedulerLock(name = "unfinished-rentals", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void run() {
        unfinished.alertDue();
    }
}
