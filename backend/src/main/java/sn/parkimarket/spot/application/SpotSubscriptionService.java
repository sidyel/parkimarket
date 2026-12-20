package sn.parkimarket.spot.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.domain.SpotSubscription;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;
import sn.parkimarket.spot.infrastructure.SpotSubscriptionRepository;

/**
 * F-CLI-42 : abonnement mensuel. Rappel 3 jours (réglable) avant l'échéance ; le renouvellement est un nouveau paiement
 * du client depuis ce rappel ; sans paiement à l'échéance, l'abonnement se termine et la place est libérée. Les fonds
 * sont libérés à la fin de chaque mois payé (8.7).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotSubscriptionService {

    private static final int BATCH = 200;

    private final SpotSubscriptionRepository subscriptions;
    private final SpotBookingRepository bookings;
    private final SpotBookingService bookingService;
    private final SpotLifecycleService lifecycle;
    private final SpotNotices notices;
    private final SettingService settings;
    private final Clock clock;

    public record Subscribed(SpotSubscription subscription, SpotBooking firstMonth) {}

    public Subscribed subscribe(UUID clientId, UUID spotId, LocalDateTime start, String plateNumber, PaymentMode mode) {
        Instant from = BusinessTime.toInstant(start).truncatedTo(java.time.temporal.ChronoUnit.MINUTES);
        if (from.isBefore(clock.instant().minus(Duration.ofMinutes(5)))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_PERIOD", "Le début de l'abonnement est passé.");
        }
        var request = new SpotBookingService.NewBooking(
                clientId, spotId, sn.parkimarket.spot.domain.SpotUnit.MOIS, 1, start, plateNumber, mode);
        // Le premier mois passe par la réservation ordinaire (mêmes règles de paiement) ; l'abonnement s'y rattache.
        SpotBooking first = bookingService.book(request);
        SpotSubscription subscription = subscriptions.save(new SpotSubscription(
                clientId, spotId, first.getParkingId(), first.getPlateNumber(), first.getPaymentMode()));
        first.attachTo(subscription.getId());
        return new Subscribed(subscription, first);
    }

    @Transactional(readOnly = true)
    public List<SpotSubscription> mine(UUID clientId) {
        return subscriptions.findByClientIdOrderByCreatedAtDesc(clientId);
    }

    /** L'abonné met fin à son abonnement : le mois en cours reste payé, il n'y aura pas de renouvellement. */
    public SpotSubscription stop(UUID clientId, UUID subscriptionId) {
        SpotSubscription subscription = subscriptions
                .findById(subscriptionId)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        subscription.end(clock.instant());
        // Un renouvellement déjà demandé et non payé n'a plus lieu d'être.
        for (SpotBooking pending : bookings.latestOf(subscriptionId, PageRequest.of(0, 1))) {
            if (pending.getStatus() == SpotBookingStatus.EN_ATTENTE_PAIEMENT) {
                lifecycle.expire(pending);
            }
        }
        return subscription;
    }

    /** Le dernier mois de l'abonnement (le plus lointain). */
    @Transactional(readOnly = true)
    public SpotBooking latest(UUID subscriptionId) {
        return bookings.latestOf(subscriptionId, PageRequest.of(0, 1)).stream()
                .findFirst()
                .orElse(null);
    }

    /**
     * F-CLI-42 : pour chaque abonnement actif, demande le mois suivant {@code spots.subscription_reminder_days} avant
     * l'échéance (rappel au client) ; à l'échéance sans paiement, l'abonnement se termine (la réservation en attente
     * expire avec son délai).
     *
     * @return le nombre de renouvellements demandés
     */
    public int renewDue() {
        Instant now = clock.instant();
        Duration ahead = Duration.ofDays(settings.getInt("spots.subscription_reminder_days"));
        int asked = 0;
        for (SpotSubscription subscription : subscriptions.active(PageRequest.of(0, BATCH))) {
            SpotBooking last = latest(subscription.getId());
            if (last == null) {
                continue;
            }
            if (last.getStatus() == SpotBookingStatus.EN_ATTENTE_PAIEMENT) {
                continue; // un paiement est attendu : le délai de la réservation décide
            }
            if (now.isBefore(last.getEndAt().minus(ahead))) {
                continue;
            }
            if (!now.isBefore(last.getEndAt())) {
                // L'échéance est passée sans renouvellement demandé : l'abonnement se termine.
                subscription.end(now);
                notices.subscriptionEnded(subscription.getClientId(), lifecycle.spot(subscription.getSpotId()));
                continue;
            }
            try {
                SpotBooking next = bookingService.bookForSubscription(
                        subscription, last.getEndAt(), subscription.getPaymentMode(), true);
                notices.renewal(
                        next,
                        lifecycle.spot(subscription.getSpotId()),
                        BusinessTime.toLocal(last.getEndAt()).toLocalDate().toString());
                asked++;
            } catch (ApiException refused) {
                // Place prise pour le mois suivant, hors service ou sans tarif mensuel : l'abonnement se termine.
                subscription.end(now);
                notices.subscriptionEnded(subscription.getClientId(), lifecycle.spot(subscription.getSpotId()));
            }
        }
        return asked;
    }
}
