package sn.parkimarket.spot.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.spot.application.SpotBookingViews.View;
import sn.parkimarket.spot.domain.SpotBookingStatus;
import sn.parkimarket.spot.domain.SpotUnit;

/** Une réservation de place, vue par le client ou par l'établissement. */
@Schema(name = "SpotBooking")
public record SpotBookingResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String reference,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID spotId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String spotNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID parkingId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String parkingName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String plateNumber,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SpotUnit unit,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int quantity,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant startAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant endAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) SpotBookingStatus status,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) PaymentMode paymentMode,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long totalAmount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long onlineAmount,
        Instant paymentExpiresAt,

        @Schema(description = "BLOQUES, LIBERES ou REMBOURSES ; vide sans paiement en ligne")
        String fundsState,

        UUID subscriptionId,
        Instant enteredAt,
        Instant exitedAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int overstayHours,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long overstayAmount) {

    static SpotBookingResponse of(View view) {
        var booking = view.booking();
        return new SpotBookingResponse(
                booking.getId(),
                booking.getReference(),
                booking.getSpotId(),
                view.spotNumber(),
                booking.getParkingId(),
                view.parkingName(),
                booking.getPlateNumber(),
                booking.getUnit(),
                booking.getQuantity(),
                booking.getStartAt(),
                booking.getEndAt(),
                booking.getStatus(),
                booking.getPaymentMode(),
                booking.getTotalAmount(),
                booking.getOnlineAmount(),
                booking.getPaymentExpiresAt(),
                view.fundsState(),
                booking.getSubscriptionId(),
                booking.getEnteredAt(),
                booking.getExitedAt(),
                booking.getOverstayHours(),
                booking.getOverstayAmount());
    }
}
