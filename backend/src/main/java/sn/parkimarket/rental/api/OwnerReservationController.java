package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.rental.application.OwnerReservationService;
import sn.parkimarket.rental.domain.Reservation;

/**
 * F-PRO-31, F-PRO-34 : l'établissement répond aux réservations, encaisse et déclare l'absence. Volontairement sans
 * {@code @RequiresFeature} : désactiver le paiement direct ne doit pas empêcher d'encaisser ce qui a été réservé.
 */
@RestController
@RequestMapping("/api/v1/owner/reservations/{id}")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerReservations")
public class OwnerReservationController {

    private final OwnerReservationService service;
    private final sn.parkimarket.rental.application.ReservationCancellationService cancellation;

    @Schema(name = "CashReceivedRequest")
    public record CashRequest(
            @NotNull @Min(1) @Schema(description = "Montant réellement reçu, en FCFA")
            Long amount,

            @Schema(description = "Moyen réel : espèces par défaut, Wave, virement…")
            PaymentChannel channel,

            @Schema(
                    description =
                            "Jour de l'encaissement, à Dakar. Aujourd'hui par défaut ; ni futur, ni avant la réservation")
            java.time.LocalDate date) {}

    @PostMapping(value = "/accept", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "acceptReservation")
    public ReservationResponse accept(@PathVariable UUID id) {
        return view(service.accept(user(), id));
    }

    @PostMapping(value = "/refuse", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "refuseReservation")
    public ReservationResponse refuse(@PathVariable UUID id) {
        return view(service.refuse(user(), id));
    }

    @PostMapping(
            value = "/cash-received",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "markCashReceived", summary = "Espèces reçues, avec le montant (F-PRO-34)")
    public ReservationResponse cashReceived(@PathVariable UUID id, @Valid @RequestBody CashRequest request) {
        return view(service.cashReceived(user(), id, request.amount(), request.channel(), request.date()));
    }

    @PostMapping(value = "/deposit-received", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "markDepositReceived", summary = "Caution reçue par l'établissement (8.2, F-PRO-32)")
    public ReservationResponse depositReceived(@PathVariable UUID id) {
        return view(service.depositReceived(user(), id));
    }

    @PostMapping(value = "/deposit-returned", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "markDepositReturned", summary = "Caution rendue en entier (8.2, F-PRO-33)")
    public ReservationResponse depositReturned(@PathVariable UUID id) {
        return view(service.depositReturned(user(), id));
    }

    @PostMapping(value = "/handover", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "markVehicleHandedOver",
            summary = "Refusé (409) : la remise passe par l'état des lieux, voir check-in (F-PRO-32)",
            deprecated = true)
    public ReservationResponse handOver(@PathVariable UUID id) {
        service.refuseHandOverWithoutInspection(user(), id);
        return null;
    }

    @PostMapping(value = "/return", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "markVehicleReturned",
            summary = "Refusé (409) : le retour passe par l'état des lieux, voir check-out (F-PRO-33)",
            deprecated = true)
    public ReservationResponse returned(@PathVariable UUID id) {
        service.refuseReturnWithoutInspection(user(), id);
        return null;
    }

    @PostMapping(value = "/no-show", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "markNoShow", summary = "Client non présenté, après le délai de tolérance")
    public ReservationResponse noShow(@PathVariable UUID id) {
        return view(service.noShow(user(), id));
    }

    @PostMapping(value = "/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "cancelReservationAsOwner", summary = "Annule : le client est remboursé à 100 % (RG-20)")
    public ReservationResponse cancel(
            @PathVariable UUID id,
            @Valid @RequestBody(required = false) MeReservationController.CancelRequest request) {
        return view(cancellation.cancelByParking(user(), id, request == null ? null : request.reason()));
    }

    private ReservationResponse view(Reservation reservation) {
        return ReservationResponse.of(reservation);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
