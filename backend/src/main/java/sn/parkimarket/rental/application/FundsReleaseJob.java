package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 8.7 : libération automatique des fonds (première moitié des longues locations, puis délai après la fin). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class FundsReleaseJob {

    private final FundsReleaseService release;

    @Scheduled(fixedDelayString = "${app.jobs.funds-release-delay:PT15M}", initialDelayString = "PT2M")
    @SchedulerLock(name = "funds-release", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void run() {
        release.releaseFirstHalves();
        release.releaseOverdue();
    }
}
