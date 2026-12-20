package sn.parkimarket.vehicle.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 13.2 : alertes d'expiration des documents des véhicules. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class DocumentExpiryJob {

    private final DocumentExpiryService expiry;

    @Scheduled(fixedDelayString = "${app.jobs.document-expiry-delay:PT6H}", initialDelayString = "PT5M")
    @SchedulerLock(name = "document-expiry", lockAtMostFor = "PT30M", lockAtLeastFor = "PT30S")
    void run() {
        expiry.run();
    }
}
