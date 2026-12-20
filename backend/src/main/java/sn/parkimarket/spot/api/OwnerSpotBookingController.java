package sn.parkimarket.spot.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.spot.application.SpotBookingViews;
import sn.parkimarket.spot.application.SpotCancellationService;
import sn.parkimarket.spot.application.SpotCashService;
import sn.parkimarket.spot.application.SpotOperations;

/** Réservations de places côté établissement : liste, espèces reçues, annulation. */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerSpotBookings")
public class OwnerSpotBookingController {

    private final SpotOperations operations;
    private final SpotCashService cash;
    private final SpotCancellationService cancellations;
    private final SpotBookingViews views;

    @Schema(name = "SpotCashReceived")
    public record CashRequest(@NotNull @Positive Long amount, PaymentChannel channel) {}

    @GetMapping(value = "/parkings/{pid}/spot-bookings", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listSpotBookings")
    public List<SpotBookingResponse> list(@PathVariable UUID pid) {
        return views.of(operations.list(user(), pid)).stream()
                .map(SpotBookingResponse::of)
                .toList();
    }

    @PostMapping(
            value = "/spot-bookings/{id}/cash-received",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "markSpotCashReceived")
    public SpotBookingResponse cashReceived(@PathVariable UUID id, @Valid @RequestBody CashRequest request) {
        return SpotBookingResponse.of(views.of(cash.collect(user(), id, request.amount(), request.channel())));
    }

    @PostMapping(value = "/spot-bookings/{id}/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "cancelSpotBookingByParking")
    public SpotBookingResponse cancel(@PathVariable UUID id) {
        return SpotBookingResponse.of(views.of(cancellations.cancelByParking(user(), id)));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
