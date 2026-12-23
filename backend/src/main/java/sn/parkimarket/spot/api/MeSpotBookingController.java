package sn.parkimarket.spot.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.spot.application.SpotBookingService;
import sn.parkimarket.spot.application.SpotBookingViews;
import sn.parkimarket.spot.application.SpotCancellationService;
import sn.parkimarket.spot.application.SpotSubscriptionService;
import sn.parkimarket.spot.domain.SpotSubscription;
import sn.parkimarket.spot.domain.SpotUnit;

/** F-CLI-41, F-CLI-42 : mes réservations de places et mes abonnements. Les heures sont celles de Dakar (RG-02). */
@RestController
@RequestMapping("/api/v1/me")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeSpotBookings")
public class MeSpotBookingController {

    private final SpotBookingService bookings;
    private final SpotCancellationService cancellations;
    private final SpotSubscriptionService subscriptions;
    private final SpotBookingViews views;

    /** Obligatoires : la place, l'unité, la durée, le début et l'immatriculation (F-CLI-41). */
    @Schema(name = "SpotBookingRequest")
    public record BookingRequest(
            @NotNull UUID spotId,
            @NotNull SpotUnit unit,
            @Min(1) @Max(365) int quantity,
            @NotNull LocalDateTime start,
            @NotBlank @Size(max = 20) String plateNumber,
            PaymentMode paymentMode) {}

    /** Un abonnement : un mois à la fois, renouvelé par le client. */
    @Schema(name = "SpotSubscriptionRequest")
    public record SubscriptionRequest(
            @NotNull UUID spotId,
            @NotNull LocalDateTime start,
            @NotBlank @Size(max = 20) String plateNumber,
            PaymentMode paymentMode) {}

    @Schema(name = "SpotSubscription")
    public record SubscriptionResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID spotId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String plateNumber,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String status,

            SpotBookingResponse currentMonth) {}

    @PostMapping(
            value = "/spot-bookings",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createSpotBooking")
    public SpotBookingResponse create(@Valid @RequestBody BookingRequest request) {
        var booking = bookings.book(new SpotBookingService.NewBooking(
                user(),
                request.spotId(),
                request.unit(),
                request.quantity(),
                request.start(),
                request.plateNumber(),
                request.paymentMode()));
        return SpotBookingResponse.of(views.of(booking));
    }

    @GetMapping(value = "/spot-bookings", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMySpotBookings")
    public List<SpotBookingResponse> list() {
        return views.of(bookings.mine(user())).stream()
                .map(SpotBookingResponse::of)
                .toList();
    }

    @GetMapping(value = "/spot-bookings/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMySpotBooking")
    public SpotBookingResponse get(@PathVariable UUID id) {
        return SpotBookingResponse.of(views.of(bookings.mine(user(), id)));
    }

    /** Le montant que l'écran a montré au client : un écart avec le calcul du serveur refuse l'annulation (409). */
    @Schema(name = "SpotCancelRequest")
    public record CancelRequest(@NotNull @PositiveOrZero Long expectedRefundAmount) {}

    @Schema(name = "SpotCancellationQuote")
    public record QuoteResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int refundPercent,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long refundAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long keptAmount,

            @Schema(description = "Place au mois : dernier instant du remboursement à 100 %")
            Instant fullRefundUntil) {}

    @GetMapping(value = "/spot-bookings/{id}/cancel-quote", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getSpotCancellationQuote", summary = "Ce que je récupère si j'annule maintenant")
    public QuoteResponse quote(@PathVariable UUID id) {
        var quote = cancellations.quote(user(), id);
        return new QuoteResponse(
                quote.refundPercent(), quote.refundAmount(), quote.keptAmount(), quote.fullRefundUntil());
    }

    @PostMapping(
            value = "/spot-bookings/{id}/cancel",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "cancelMySpotBooking",
            summary = "409 REFUND_CHANGED si le montant affiché n'est plus le bon")
    public SpotBookingResponse cancel(@PathVariable UUID id, @Valid @RequestBody CancelRequest request) {
        return SpotBookingResponse.of(
                views.of(cancellations.cancelByClient(user(), id, request.expectedRefundAmount())));
    }

    @PostMapping(
            value = "/spot-subscriptions",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createSpotSubscription")
    public SubscriptionResponse subscribe(@Valid @RequestBody SubscriptionRequest request) {
        var made = subscriptions.subscribe(
                user(), request.spotId(), request.start(), request.plateNumber(), request.paymentMode());
        return response(made.subscription());
    }

    @GetMapping(value = "/spot-subscriptions", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMySpotSubscriptions")
    public List<SubscriptionResponse> subscriptions() {
        return subscriptions.mine(user()).stream().map(this::response).toList();
    }

    @PostMapping(value = "/spot-subscriptions/{id}/stop", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "stopMySpotSubscription", summary = "Pas de renouvellement ; le mois payé reste acquis")
    public SubscriptionResponse stop(@PathVariable UUID id) {
        return response(subscriptions.stop(user(), id));
    }

    private SubscriptionResponse response(SpotSubscription subscription) {
        var latest = subscriptions.latest(subscription.getId());
        return new SubscriptionResponse(
                subscription.getId(),
                subscription.getSpotId(),
                subscription.getPlateNumber(),
                subscription.getStatus().name(),
                latest == null ? null : SpotBookingResponse.of(views.of(latest)));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
