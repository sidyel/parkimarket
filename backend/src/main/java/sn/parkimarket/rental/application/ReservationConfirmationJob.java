package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** RG-18 : sans réponse de l'établissement dans le délai, la réservation expire et l'acompte est remboursé. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class ReservationConfirmationJob {

    private final ReservationExpiryService expiry;

    @Scheduled(fixedDelayString = "${app.jobs.confirmation-expiry-delay:PT5M}", initialDelayString = "PT45S")
    @SchedulerLock(name = "reservation-confirmation-expiry", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    void run() {
        expiry.expireUnanswered();
    }
}
