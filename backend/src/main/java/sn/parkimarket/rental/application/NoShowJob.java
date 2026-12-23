package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 8.4 : une absence non contestée à l'heure limite libère la part gardée. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class NoShowJob {

    private final NoShowService noShows;

    @Scheduled(fixedDelayString = "${app.jobs.no-show-delay:PT15M}", initialDelayString = "PT3M")
    @SchedulerLock(name = "no-show-settlement", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void run() {
        noShows.settleElapsed();
    }
}
