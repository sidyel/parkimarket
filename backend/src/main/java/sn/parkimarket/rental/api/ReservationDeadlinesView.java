package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;

/** Les heures limites d'une réservation, seulement celles qui courent encore dans son état actuel. */
@Schema(name = "ReservationDeadlines")
public record ReservationDeadlinesView(
        @Schema(description = "Réponse de l'établissement attendue avant (RG-18)")
        Instant confirmation,

        @Schema(description = "Client attendu jusqu'à ; ensuite il peut être déclaré non présenté (8.4)")
        Instant noShow,

        @Schema(description = "Réponse du client sur le paiement direct attendue avant (8.4)")
        Instant clientConfirmation,

        @Schema(description = "Première libération des fonds d'une longue location (8.7)")
        Instant firstRelease,

        @Schema(description = "Part libérée à la première échéance, en %")
        Integer firstReleasePercent,

        @Schema(description = "Libération des fonds au plus tard, sans « Véhicule rendu » (8.7)")
        Instant release,

        @Schema(description = "Le client peut contester son absence jusqu'à cette heure (8.4)")
        Instant noShowContest) {

    static ReservationDeadlinesView of(Reservation reservation) {
        ReservationStatus status = reservation.getStatus();
        boolean running = status == ReservationStatus.EN_COURS;
        boolean online = running && reservation.getPaymentMode() != PaymentMode.ESPECES;
        boolean contestable = status == ReservationStatus.NON_PRESENTE
                && reservation.getNoShowSettledAt() == null
                && reservation.getNoShowContestedAt() == null;
        Instant firstRelease = online ? reservation.getFirstReleaseAt() : null;
        return new ReservationDeadlinesView(
                status == ReservationStatus.EN_ATTENTE_CONFIRMATION ? reservation.getConfirmationDeadline() : null,
                status == ReservationStatus.CONFIRMEE ? reservation.getNoShowAt() : null,
                reservation.getClientConfirmationDeadline(),
                firstRelease,
                firstRelease == null ? null : reservation.getFirstReleasePercent(),
                online ? reservation.getAutoReleaseAt() : null,
                contestable ? reservation.getNoShowContestUntil() : null);
    }
}
