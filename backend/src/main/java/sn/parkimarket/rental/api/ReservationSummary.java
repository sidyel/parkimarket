package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;

/** Une ligne de liste de réservations (F-CLI-27, F-PRO-30). */
@Schema(name = "ReservationSummary")
public record ReservationSummary(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reference,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReservationStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID listingId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String listingTitle,

        @Schema(description = "Nom du client, pour l'établissement")
        String clientName,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant start,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant end,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMode paymentMode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long onlineAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean withChauffeur,

        @Schema(description = "Heures limites en cours sur cette réservation")
        ReservationDeadlinesView deadlines,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Paiement direct encore à saisir (F-PRO-34)")
        boolean cashAwaited,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Caution, payée à part (8.2)")
        long depositAmount,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) sn.parkimarket.rental.domain.DepositStatus depositStatus,

        @Schema(description = "CONFIRMEE ou ANNULEE quand l'absence est réglée (8.4)")
        String noShowDecision) {

    ReservationSummary clientAnswered() {
        var d = deadlines;
        return new ReservationSummary(
                id,
                reference,
                status,
                listingId,
                listingTitle,
                clientName,
                start,
                end,
                paymentMode,
                totalAmount,
                onlineAmount,
                withChauffeur,
                new ReservationDeadlinesView(
                        d.confirmation(),
                        d.noShow(),
                        null,
                        d.firstRelease(),
                        d.firstReleasePercent(),
                        d.release(),
                        null),
                createdAt,
                cashAwaited,
                depositAmount,
                depositStatus,
                noShowDecision);
    }

    ReservationSummary withCashAwaited(boolean awaited) {
        return new ReservationSummary(
                id,
                reference,
                status,
                listingId,
                listingTitle,
                clientName,
                start,
                end,
                paymentMode,
                totalAmount,
                onlineAmount,
                withChauffeur,
                deadlines,
                createdAt,
                awaited,
                depositAmount,
                depositStatus,
                noShowDecision);
    }

    static ReservationSummary of(Reservation reservation, String listingTitle, String clientName) {
        return new ReservationSummary(
                reservation.getId(),
                reservation.getReference(),
                reservation.getStatus(),
                reservation.getListingId(),
                listingTitle,
                clientName,
                reservation.getStartAt(),
                reservation.getEndAt(),
                reservation.getPaymentMode(),
                reservation.getTotalAmount(),
                reservation.getOnlineAmount(),
                reservation.isWithChauffeur(),
                ReservationDeadlinesView.of(reservation),
                reservation.getCreatedAt(),
                false,
                reservation.getDepositAmount(),
                reservation.getDepositStatus(),
                reservation.getNoShowDecision());
    }
}
