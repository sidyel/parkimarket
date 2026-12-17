package sn.parkimarket.messaging.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 13.2 : SMS « nouveau message » pour les messages restés non lus. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class MessagingSmsJob {

    private final MessagingService messaging;

    @Scheduled(fixedDelayString = "${app.jobs.message-sms-delay:PT5M}", initialDelayString = "PT3M")
    @SchedulerLock(name = "messaging-sms", lockAtMostFor = "PT10M", lockAtLeastFor = "PT30S")
    void sendDueSms() {
        messaging.sendDueSms();
    }
}
