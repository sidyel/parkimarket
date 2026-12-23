package sn.parkimarket.spot.application;

import java.time.Duration;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.spot.domain.SpotBooking;
import sn.parkimarket.spot.domain.SpotUnit;

/**
 * F-CLI-41, F-CLI-42, RG-21 : barème d'annulation d'une place au mois (renouvellements compris). Il reprend la politique
 * SOUPLE des réglages `cancellation.souple.*` (aucune valeur dans le code) ; il est figé sur la réservation à sa
 * création. À l'heure et au jour : 100 % jusqu'au début.
 */
@Component
@RequiredArgsConstructor
public class SpotCancellationTerms {

    private static final String PREFIX = "cancellation.souple.";

    /** @param windowHours remboursement avant : jusqu'à ce nombre d'heures avant le début */
    public record Terms(int windowHours, int beforePercent, int afterPercent) {

        /** Part remboursée si l'on annule à cet instant, pour une réservation qui commence à `start`. */
        public int refundPercent(Instant start, Instant now) {
            boolean inWindow = !now.isAfter(start.minus(Duration.ofHours(windowHours)));
            return inWindow ? beforePercent : afterPercent;
        }

        /** Dernier instant du remboursement « avant ». */
        public Instant fullRefundUntil(Instant start) {
            return start.minus(Duration.ofHours(windowHours));
        }
    }

    private final SettingService settings;

    /** Le barème en vigueur : celui que le client voit avant de payer. */
    public Terms current() {
        return new Terms(
                settings.getInt(PREFIX + "window_hours"),
                settings.getInt(PREFIX + "before_percent"),
                settings.getInt(PREFIX + "after_percent"));
    }

    /** Le barème d'une réservation : figé à sa création, vide pour une place à l'heure ou au jour. */
    public Terms of(SpotBooking booking) {
        if (booking.getUnit() != SpotUnit.MOIS) {
            return null;
        }
        if (booking.getCancellationWindowHours() == null) {
            return current();
        }
        return new Terms(
                booking.getCancellationWindowHours(),
                booking.getCancellationBeforePercent(),
                booking.getCancellationAfterPercent());
    }
}
