package sn.parkimarket.notification.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.notification.domain.NotificationPreference;
import sn.parkimarket.notification.infrastructure.NotificationPreferenceRepository;

/** Préférences de canaux (13.2) : sans ligne, tout est activé. */
@Service
@RequiredArgsConstructor
@Transactional
public class NotificationPreferenceService {

    public record Preferences(boolean sms, boolean email) {}

    private final NotificationPreferenceRepository preferences;

    @Transactional(readOnly = true)
    public Preferences of(UUID userId) {
        return preferences
                .findByUserId(userId)
                .map(found -> new Preferences(found.isSmsEnabled(), found.isEmailEnabled()))
                .orElse(new Preferences(true, true));
    }

    public Preferences save(UUID userId, boolean sms, boolean email) {
        preferences
                .findByUserId(userId)
                .ifPresentOrElse(
                        found -> found.change(sms, email),
                        () -> preferences.save(new NotificationPreference(userId, sms, email)));
        return new Preferences(sms, email);
    }
}
