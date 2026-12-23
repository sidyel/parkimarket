package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/**
 * 9.6, décision du 23/12/2026 : une location restée {@code CONFIRMEE} après sa fin prévue (ni remise, ni absence, ni
 * annulation) donne, au bout de {@code rental.unfinished_alert_hours} (24 h), une seule alerte « À traiter », quel que
 * soit le mode de paiement, et l'établissement est prévenu. Rien n'est libéré automatiquement. L'administrateur décide
 * avec un motif : la location n'a pas eu lieu (client remboursé à 100 %, aucune commission, {@code ANNULEE_PARKING}) ou
 * elle a eu lieu (fonds libérés avec commission au taux figé, {@code TERMINEE} ; l'établissement peut encore saisir
 * « Paiement reçu »). L'alerte se ferme si l'établissement déclare l'absence, annule ou remet le véhicule entre-temps.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class UnfinishedRentalService {

    public static final String TYPE = "RENTAL_UNFINISHED";
    public static final String HELD = "LOCATION_TENUE";
    public static final String NOT_HELD = "LOCATION_NON_TENUE";
    public static final String NOTHING_TO_DECIDE = "UNFINISHED_NOTHING_TO_DECIDE";

    private static final int BATCH = 200;

    private final ReservationRepository reservations;
    private final AdminAlertService alerts;
    private final SettingService settings;
    private final ReservationCancellationService cancellation;
    private final FundsReleaseService funds;
    private final ReservationNotices notices;
    private final Clock clock;

    /** @return nombre d'alertes créées */
    public int alertDue() {
        var now = clock.instant();
        var cutoff = now.minus(Duration.ofHours(settings.getInt("rental.unfinished_alert_hours")));
        int opened = 0;
        for (Reservation due : reservations.dueForUnfinishedAlert(cutoff, PageRequest.of(0, BATCH))) {
            Reservation reservation = reservations.lockById(due.getId()).orElseThrow();
            if (reservation.getStatus() != ReservationStatus.CONFIRMEE || reservation.isUnfinishedAlerted()) {
                continue;
            }
            alerts.open(
                    TYPE,
                    "RESERVATION",
                    reservation.getId(),
                    reservation.getParkingId(),
                    "Location " + reservation.getReference() + " restée confirmée après sa fin prévue : à trancher");
            reservation.unfinishedAlerted(now);
            notices.unfinished(reservation);
            opened++;
        }
        return opened;
    }

    /** Appelé par le traitement de l'alerte : le motif est obligatoire. */
    public void decide(UUID reservationId, String choice, String note) {
        Reservation reservation = reservations.lockById(reservationId).orElseThrow();
        if (reservation.getStatus() != ReservationStatus.CONFIRMEE) {
            throw new ApiException(HttpStatus.CONFLICT, NOTHING_TO_DECIDE, "Cette location n'a plus rien à trancher.");
        }
        String label;
        if (HELD.equals(choice)) {
            funds.completeHeld(reservation);
            label = "la location a eu lieu, les fonds payés en ligne sont libérés à l'établissement";
        } else {
            cancellation.cancelNotHeld(reservation, note);
            label = "la location n'a pas eu lieu, le client est remboursé à 100 %";
        }
        notices.unfinishedDecided(reservation, label);
    }
}
