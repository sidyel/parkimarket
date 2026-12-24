package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** F-CLI-27 : demandes sans réponse et suppléments non payés à temps. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class ReservationExtensionJob {

    private final ReservationExtensionService extensions;

    @Scheduled(fixedDelayString = "${app.jobs.extension-delay:PT1M}", initialDelayString = "PT45S")
    @SchedulerLock(name = "reservation-extension", lockAtMostFor = "PT5M", lockAtLeastFor = "PT20S")
    void run() {
        extensions.expireUnanswered();
        extensions.expireUnpaid();
    }
}
