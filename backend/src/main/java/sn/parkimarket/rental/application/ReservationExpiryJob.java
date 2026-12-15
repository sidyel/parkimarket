package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Tâche planifiée : un seul serveur à la fois l'exécute (ShedLock). Désactivée en test (`app.jobs.enabled`). */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class ReservationExpiryJob {

    private final ReservationExpiryService expiry;

    @Scheduled(fixedDelayString = "${app.jobs.payment-expiry-delay:PT1M}", initialDelayString = "PT30S")
    @SchedulerLock(name = "reservation-payment-expiry", lockAtMostFor = "PT5M", lockAtLeastFor = "PT20S")
    void run() {
        expiry.expireDue();
    }
}
