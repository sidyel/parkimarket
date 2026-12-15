package sn.parkimarket.rental.application;

import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;

/** Heure limite de réponse de l'établissement (RG-18) : 24 h (réglable), ou le début de la location si plus tôt. */
@Component
@RequiredArgsConstructor
class ReservationDeadlines {

    private final SettingService settings;

    Instant confirmation(Instant now, Instant start) {
        Instant limit = now.plus(Duration.ofHours(settings.getInt("rental.confirmation_hours")));
        return limit.isBefore(start) ? limit : start;
    }
}
