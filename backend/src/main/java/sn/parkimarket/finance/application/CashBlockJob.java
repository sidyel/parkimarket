package sn.parkimarket.finance.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** F-ADM-35, 13.2 : blocage des espèces et message « Blocage des espèces » à l'établissement. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class CashBlockJob {

    private final CashBlockService cashBlocks;

    @Scheduled(fixedDelayString = "${app.jobs.cash-block-delay:PT30M}", initialDelayString = "PT4M")
    @SchedulerLock(name = "cash-block", lockAtMostFor = "PT20M", lockAtLeastFor = "PT30S")
    void run() {
        cashBlocks.refresh();
    }
}
