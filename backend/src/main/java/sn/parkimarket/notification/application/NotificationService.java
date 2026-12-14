package sn.parkimarket.notification.application;

import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.notification.domain.Notification;
import sn.parkimarket.notification.infrastructure.NotificationRepository;

/** 13.2 : toujours dans l'application ; SMS et e-mail après validation de la transaction. */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notifications;
    private final ApplicationEventPublisher events;

    @Transactional(propagation = Propagation.MANDATORY)
    public void send(Notice notice) {
        List<String> channels = new ArrayList<>(List.of("APP"));
        if (notice.phone() != null) {
            channels.add("SMS");
        }
        if (notice.email() != null) {
            channels.add("EMAIL");
        }
        notifications.save(new Notification(
                notice.userId(),
                notice.type(),
                notice.title(),
                notice.body(),
                notice.link(),
                String.join(",", channels)));
        events.publishEvent(notice);
    }
}
