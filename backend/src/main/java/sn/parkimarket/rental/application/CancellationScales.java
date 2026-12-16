package sn.parkimarket.rental.application;

import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.listing.application.RentalPolicyService;
import sn.parkimarket.rental.domain.CancellationScale;
import sn.parkimarket.rental.domain.Reservation;

/** Barème d'annulation (9.3) : lu en base à la création de la réservation, puis figé sur elle. */
@Component
@RequiredArgsConstructor
class CancellationScales {

    private final RentalPolicyService policies;
    private final SettingService settings;

    /** Le barème que l'établissement propose maintenant. */
    CancellationScale current(UUID parkingId) {
        String prefix = "cancellation."
                + policies.of(parkingId).cancellationPolicy().name().toLowerCase(Locale.ROOT);
        return new CancellationScale(
                settings.getInt(prefix + ".window_hours"),
                settings.getInt(prefix + ".before_percent"),
                settings.getInt(prefix + ".after_percent"));
    }

    /** Le barème accepté par le client. Une ligne sans barème figé (antérieure à V39) prend celui du moment. */
    CancellationScale of(Reservation reservation) {
        if (reservation.getCancellationWindowHours() == null) {
            return current(reservation.getParkingId());
        }
        return new CancellationScale(
                reservation.getCancellationWindowHours(),
                reservation.getCancellationBeforePercent(),
                reservation.getCancellationAfterPercent());
    }
}
