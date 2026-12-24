package sn.parkimarket.rental.application;

import java.time.Clock;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationExtension;

/**
 * F-CLI-27 : ce que devient une réservation quand sa prolongation entre en vigueur. À part du service de prolongation :
 * le paiement en ligne (qui l'appelle) ne doit pas dépendre du module de paiement qu'utilise ce service.
 */
@Component
@RequiredArgsConstructor
class ExtensionEffects {

    private final ReservationDeadlines deadlines;
    private final ReservationNotices notices;
    private final Clock clock;

    /** Le supplément en ligne est payé à temps. */
    void paid(Reservation reservation, ReservationExtension extension) {
        extension.paid(clock.instant());
        apply(reservation, extension);
        notices.extensionPaid(reservation, extension);
    }

    /** Le supplément arrive après le délai mais le véhicule est libre : la prolongation est rétablie. */
    void paidLate(Reservation reservation, ReservationExtension extension) {
        extension.paidLate(clock.instant());
        apply(reservation, extension);
        notices.extensionPaid(reservation, extension);
    }

    /** La nouvelle fin, la durée et le supplément s'ajoutent ; la libération des fonds suit la nouvelle fin. */
    void apply(Reservation reservation, ReservationExtension extension) {
        reservation.applyExtension(
                extension.getRequestedEndAt(),
                extension.getDaysAfter(),
                extension.getSupplement(),
                extension.isOnline() && extension.getSupplement() > 0);
        deadlines.extended(reservation);
    }
}
