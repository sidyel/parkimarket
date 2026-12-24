package sn.parkimarket.rental.application;

import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.rental.domain.Reservation;

/**
 * Le seul endroit où les délais des réglages sont lus : au moment où un compte à rebours démarre. L'heure obtenue est
 * enregistrée sur la réservation, et c'est elle que lisent ensuite les tâches planifiées et les écrans.
 */
@Component
@RequiredArgsConstructor
class ReservationDeadlines {

    private final SettingService settings;

    /** RG-18 : heure limite de réponse de l'établissement, ou le début de la location si plus tôt. */
    Instant confirmation(Instant now, Instant start) {
        Instant limit = now.plus(hours("rental.confirmation_hours"));
        return limit.isBefore(start) ? limit : start;
    }

    /** 8.4 : à appeler chaque fois qu'une réservation peut être devenue confirmée. */
    void confirmed(Reservation reservation) {
        reservation.startNoShowCountdown(
                reservation.getStartAt().plus(Duration.ofMinutes(settings.getInt("rental.no_show_delay_minutes"))));
    }

    /** 8.7 : à la remise du véhicule. Le seuil et la part des longues locations sont ceux de cet instant. */
    void handedOver(Reservation reservation) {
        boolean longRental = reservation.getDays() > settings.getInt("payment.long_rental_days");
        reservation.startReleaseCountdowns(
                reservation.getEndAt().plus(hours("payment.auto_release_hours")),
                longRental
                        ? reservation.getHandedOverAt().plus(hours("payment.long_rental_first_release_hours"))
                        : null,
                settings.getInt("payment.long_rental_first_release_percent"));
    }

    /** F-CLI-27 : après une prolongation, la libération automatique des fonds suit la nouvelle fin. */
    void extended(Reservation reservation) {
        reservation.rescheduleAutoRelease(reservation.getEndAt().plus(hours("payment.auto_release_hours")));
    }

    /** 8.4, étape 5 : à la saisie de l'encaissement, quelle que soit la date déclarée du paiement. */
    void cashRecorded(Reservation reservation, Instant now) {
        reservation.startClientConfirmationCountdown(now.plus(hours("payment.client_confirmation_hours")));
    }

    /** 8.5 : quand la location se termine. */
    void completed(Reservation reservation, Instant now) {
        reservation.startUncollectedCountdown(now.plus(hours("payment.uncollected_alert_hours")));
    }

    private Duration hours(String key) {
        return Duration.ofHours(settings.getInt(key));
    }
}
