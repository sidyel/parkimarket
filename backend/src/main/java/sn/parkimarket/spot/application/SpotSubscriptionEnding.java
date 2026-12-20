package sn.parkimarket.spot.application;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.infrastructure.ParkingSpotRepository;
import sn.parkimarket.spot.infrastructure.SpotSubscriptionRepository;

/**
 * Fin d'un abonnement quand un de ses mois n'est pas payé ou est annulé (F-CLI-42). Séparé du cycle de vie pour que le
 * port de paiement ne dépende pas du service de paiement (pas de cycle entre les deux).
 */
@Component
@RequiredArgsConstructor
class SpotSubscriptionEnding {

    private final SpotSubscriptionRepository subscriptions;
    private final ParkingSpotRepository spots;
    private final SpotNotices notices;
    private final Clock clock;

    void endOf(SpotBooking booking) {
        if (booking.getSubscriptionId() == null) {
            return;
        }
        subscriptions.findById(booking.getSubscriptionId()).ifPresent(subscription -> {
            if (subscription.isActive()) {
                subscription.end(clock.instant());
                spots.findById(booking.getSpotId())
                        .ifPresent(spot -> notices.subscriptionEnded(subscription.getClientId(), spot));
            }
        });
    }

    /** La place peut-elle encore servir à une réservation rétablie ? */
    boolean spotUsable(SpotBooking booking) {
        return spots.findById(booking.getSpotId())
                .filter(spot -> spot.getDeletedAt() == null && !spot.isOutOfService())
                .isPresent();
    }
}
