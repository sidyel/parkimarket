package sn.parkimarket.spot.application;

import java.time.Clock;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.infrastructure.SpotBookingRepository;

/**
 * 8.5 : une place terminée (véhicule sorti, ou période finie sans entrée) dont le paiement direct ou le solde du mode
 * mixte n'est toujours pas encaissé {@code payment.uncollected_alert_hours} (24 h) après apparaît dans les alertes de
 * l'administrateur. Même règle que pour une location terminée.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SpotCashFollowUp {

    public static final String NOT_COLLECTED = "SPOT_NOT_COLLECTED";
    private static final int BATCH = 200;

    private final SpotBookingRepository bookings;
    private final PaymentService payments;
    private final AdminAlertService alerts;
    private final SettingService settings;
    private final Clock clock;

    /** À appeler quand la réservation vient de se terminer. */
    void completed(SpotBooking booking) {
        booking.startUncollectedCountdown(
                clock.instant().plus(Duration.ofHours(settings.getInt("payment.uncollected_alert_hours"))));
    }

    /** @return nombre d'alertes ouvertes */
    public int alertUncollected() {
        int opened = 0;
        for (SpotBooking due : bookings.dueForCollectionCheck(clock.instant(), PageRequest.of(0, BATCH))) {
            SpotBooking booking = bookings.lockById(due.getId()).orElseThrow();
            if (booking.getUncollectedAlertAt() == null) {
                continue;
            }
            if (payments.cashAwaited(TransactionType.PLACE, booking.getId())) {
                alerts.open(
                        NOT_COLLECTED,
                        "SPOT_BOOKING",
                        booking.getId(),
                        booking.getParkingId(),
                        "Place " + booking.getReference() + " terminée sans encaissement confirmé");
                opened++;
            }
            booking.uncollectedChecked();
        }
        return opened;
    }
}
