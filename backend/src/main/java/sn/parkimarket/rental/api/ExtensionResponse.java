package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import sn.parkimarket.rental.application.ReservationExtensionService.Estimate;
import sn.parkimarket.rental.domain.ExtensionStatus;
import sn.parkimarket.rental.domain.ReservationExtension;

/** F-CLI-27 : une demande de prolongation, vue par le client ou par l'établissement. */
@Schema(name = "ReservationExtension")
public record ExtensionResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) ExtensionStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant previousEnd,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant newEnd,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int days,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA, 0 si le prix déjà fixé suffit")
        long supplement,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Commission au taux figé de la réservation")
        long commission,

        @Schema(
                requiredMode = Schema.RequiredMode.REQUIRED,
                description = "Se paie en ligne plutôt qu'à l'établissement")
        boolean online,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Réponse attendue avant cette heure")
        Instant answerBy,

        @Schema(description = "Heure limite du paiement en ligne, une fois acceptée")
        Instant paymentExpiresAt) {

    static ExtensionResponse of(ReservationExtension extension) {
        return new ExtensionResponse(
                extension.getStatus(),
                extension.getPreviousEndAt(),
                extension.getRequestedEndAt(),
                extension.getDaysAfter(),
                extension.getSupplement(),
                extension.getCommission(),
                extension.isOnline(),
                extension.getAnswerBy(),
                extension.getPaymentExpiresAt());
    }

    /** Le prix d'une prolongation, avant toute demande. */
    @Schema(name = "ExtensionQuote")
    public record Quote(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant previousEnd,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant newEnd,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int days,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long supplement,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long commission,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean online) {

        static Quote of(Estimate estimate) {
            return new Quote(
                    estimate.previousEnd(),
                    estimate.newEnd(),
                    estimate.days(),
                    estimate.supplement(),
                    estimate.commission(),
                    estimate.online());
        }
    }
}
