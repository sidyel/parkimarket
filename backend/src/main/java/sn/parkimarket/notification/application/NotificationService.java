package sn.parkimarket.notification.application;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.notification.domain.Notification;
import sn.parkimarket.notification.infrastructure.NotificationRepository;

/**
 * 13.2 : toujours dans l'application ; SMS et e-mail après validation de la transaction, selon les préférences. Les
 * messages de sécurité (code OTP, alertes de sécurité) ne passent pas par ici : ils ignorent les préférences.
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notifications;
    private final NotificationPreferenceService preferences;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    @Transactional(propagation = Propagation.MANDATORY)
    public void send(Notice notice) {
        var chosen = preferences.of(notice.userId());
        // Un canal coupé par l'utilisateur n'est ni utilisé ni noté parmi les canaux du message.
        Notice delivered = new Notice(
                notice.userId(),
                notice.type(),
                notice.title(),
                notice.body(),
                notice.link(),
                chosen.email() ? notice.email() : null,
                chosen.sms() ? notice.phone() : null,
                notice.sms());
        List<String> channels = new ArrayList<>(List.of("APP"));
        if (delivered.phone() != null) {
            channels.add("SMS");
        }
        if (delivered.email() != null) {
            channels.add("EMAIL");
        }
        notifications.save(new Notification(
                notice.userId(),
                notice.type(),
                notice.title(),
                notice.body(),
                notice.link(),
                String.join(",", channels)));
        events.publishEvent(delivered);
    }

    /** SMS seul, sans nouvelle ligne dans le centre : l'alerte a déjà été faite dans l'application (13.2). */
    @Transactional(propagation = Propagation.MANDATORY)
    public void sendSmsOnly(UUID userId, String phone, String text) {
        if (phone != null && preferences.of(userId).sms()) {
            events.publishEvent(new Notice(userId, "SMS", "", "", null, null, phone, text));
        }
    }

    /** F-CLI-55 : le centre de notifications d'un utilisateur, les plus récentes d'abord. */
    @Transactional(readOnly = true)
    public List<Notification> latest(UUID userId) {
        return notifications.findTop50ByUserIdOrderByCreatedAtDesc(userId);
    }

    @Transactional(readOnly = true)
    public long unread(UUID userId) {
        return notifications.countByUserIdAndReadAtIsNull(userId);
    }

    @Transactional
    public void readAll(UUID userId) {
        notifications.readAll(userId, clock.instant());
    }

    @Transactional
    public void read(UUID userId, UUID id) {
        Notification notification = notifications
                .findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        notification.markRead(clock.instant());
    }
}
