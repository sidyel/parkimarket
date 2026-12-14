package sn.parkimarket.notification.application;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/** Un échec d'envoi n'annule jamais la décision qu'il annonce. */
@Slf4j
@Component
@RequiredArgsConstructor
class NoticeSender {

    private final SmsSender sms;
    private final EmailSender email;

    @Async
    @TransactionalEventListener
    void send(Notice notice) {
        if (notice.phone() != null) {
            attempt(() -> sms.send(notice.phone(), notice.sms()));
        }
        if (notice.email() != null) {
            attempt(() -> email.send(notice.email(), notice.title(), notice.body()));
        }
    }

    private static void attempt(Runnable send) {
        try {
            send.run();
        } catch (RuntimeException ex) {
            log.error("Échec d'envoi d'une notification ({})", ex.getClass().getSimpleName());
        }
    }
}
