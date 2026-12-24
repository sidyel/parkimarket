package sn.parkimarket.alert.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Chaque heure, les messages groupés des alertes de recherche arrivés à leur heure (F-CLI-17). Désactivée en test. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class SearchAlertJob {

    private final SearchAlertService alerts;

    @Scheduled(fixedDelayString = "${app.jobs.search-alerts-delay:PT1H}", initialDelayString = "PT2M")
    @SchedulerLock(name = "search-alerts", lockAtMostFor = "PT30M", lockAtLeastFor = "PT1M")
    void run() {
        alerts.sendDue();
    }
}
