package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.domain.ReservationStatus;

/** Une réservation telle que son client la voit. Les montants sont en FCFA. */
@Schema(name = "Reservation")
public record ReservationResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reference,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ReservationStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID listingId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant start,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant end,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int days,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean withChauffeur,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMode paymentMode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long baseAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long chauffeurAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long optionsAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long discountAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long serviceFee,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalAmount,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Caution, payée à part")
        long depositAmount,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "État de la caution (8.2)")
        sn.parkimarket.rental.domain.DepositStatus depositStatus,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Part de la caution retenue")
        long depositWithheld,

        @Schema(description = "Heure limite de paiement, tant que la réservation attend son paiement")
        Instant paymentExpiresAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Part payée en ligne (total, acompte ou 0)")
        long onlineAmount,

        @Schema(description = "Heure limite de réponse de l'établissement (RG-18)")
        Instant confirmationDeadline,

        @Schema(description = "Heures limites en cours sur cette réservation")
        ReservationDeadlinesView deadlines,

        @Schema(description = "BLOQUES, LIBERES ou REMBOURSES ; vide sans paiement en ligne (8.7)")
        String fundsState,

        @Schema(description = "CONFIRMEE ou ANNULEE quand l'absence est réglée (8.4)")
        String noShowDecision,

        @Schema(description = "Encaissement direct en attente de la réponse du client (8.4, étape 5)")
        CashConfirmation cashConfirmation,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<Option> options) {

    @Schema(name = "CashConfirmation")
    public record CashConfirmation(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Référence du paiement")
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Montant déclaré reçu, FCFA")
            long amount) {}

    @Schema(name = "ReservationOption")
    public record Option(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long amount) {}

    public static ReservationResponse of(Reservation reservation) {
        return of(reservation, null);
    }

    public static ReservationResponse of(Reservation reservation, String fundsState) {
        return of(reservation, fundsState, null);
    }

    public static ReservationResponse of(
            Reservation reservation, String fundsState, CashConfirmation cashConfirmation) {
        return new ReservationResponse(
                reservation.getId(),
                reservation.getReference(),
                reservation.getStatus(),
                reservation.getListingId(),
                reservation.getStartAt(),
                reservation.getEndAt(),
                reservation.getDays(),
                reservation.isWithChauffeur(),
                reservation.getPaymentMode(),
                reservation.getBaseAmount(),
                reservation.getChauffeurAmount(),
                reservation.getOptionsAmount(),
                reservation.getDiscountAmount(),
                reservation.getServiceFee(),
                reservation.getTotalAmount(),
                reservation.getDepositAmount(),
                reservation.getDepositStatus(),
                reservation.getDepositWithheld(),
                reservation.getPaymentExpiresAt(),
                reservation.getOnlineAmount(),
                reservation.getConfirmationDeadline(),
                ReservationDeadlinesView.of(reservation),
                fundsState,
                reservation.getNoShowDecision(),
                cashConfirmation,
                reservation.getOptions().stream()
                        .map(option -> new Option(option.name(), option.amount()))
                        .toList());
    }
}
