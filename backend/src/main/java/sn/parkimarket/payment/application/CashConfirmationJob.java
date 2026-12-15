package sn.parkimarket.payment.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Sans réponse du client sous 72 h (réglable), l'encaissement direct est considéré comme confirmé. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class CashConfirmationJob {

    private final PaymentService payments;

    @Scheduled(fixedDelayString = "${app.jobs.cash-confirmation-delay:PT15M}", initialDelayString = "PT1M")
    @SchedulerLock(name = "cash-client-confirmation", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    void run() {
        payments.autoConfirmCash();
    }
}
