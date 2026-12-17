package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.OwnerReservationService;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.rental.domain.ReservationStatus;

/** F-PRO-30 : les réservations d'un établissement (le contrôle d'appartenance est fait par le service). */
@RestController
@RequestMapping("/api/v1/owner/parkings/{parkingId}/reservations")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerReservations")
public class OwnerParkingReservationController {

    private final OwnerReservationService service;
    private final ReservationService reservations;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listParkingReservations", summary = "Réservations de l'établissement")
    public List<ReservationSummary> list(
            @PathVariable UUID parkingId,
            @RequestParam(required = false) ReservationStatus status,
            @RequestParam(required = false) UUID vehicleId,
            @RequestParam(required = false) sn.parkimarket.rental.domain.PaymentMode paymentMode,
            @RequestParam(required = false)
                    @org.springframework.format.annotation.DateTimeFormat(
                            iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                    java.time.LocalDate from,
            @RequestParam(required = false)
                    @org.springframework.format.annotation.DateTimeFormat(
                            iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE)
                    java.time.LocalDate to,
            @RequestParam(required = false) String reference) {
        var filter = new OwnerReservationService.Filter(status, vehicleId, paymentMode, from, to, reference);
        return service.ofParking(CurrentUser.id().orElseThrow(), parkingId, filter).stream()
                .map(reservation -> ReservationSummary.of(
                        reservation,
                        reservations.titleOf(reservation.getListingId()),
                        service.clientName(reservation.getClientId())))
                // Le délai de réponse du client ne se montre plus une fois qu'il a répondu.
                .map(summary ->
                        summary.deadlines().clientConfirmation() == null || service.awaitsClientAnswer(summary.id())
                                ? summary
                                : summary.clientAnswered())
                .map(summary -> summary.withCashAwaited(service.awaitsCash(summary.id())))
                .toList();
    }
}
