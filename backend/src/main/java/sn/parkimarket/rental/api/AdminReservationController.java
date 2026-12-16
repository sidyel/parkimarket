package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/** F-ADM-02 : une réservation et ses paiements, en lecture seule, pour traiter une alerte. */
@RestController
@RequestMapping("/api/v1/admin/reservations/{id}")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminReservations")
public class AdminReservationController {

    private final ReservationRepository reservations;
    private final ReservationService service;
    private final PaymentService payments;

    @Schema(name = "AdminReservationPayment")
    public record PaymentLine(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String purpose,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long amount,

            @Schema(description = "Paiement direct : montant déclaré reçu par l'établissement")
            Long receivedAmount,

            @Schema(description = "Réponse du client ; vide tant qu'il n'a pas répondu")
            Boolean clientConfirmed,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Jugé non reçu par l'administrateur")
            boolean receiptRejected) {}

    @Schema(name = "AdminReservation")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reference,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String status,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String listingTitle,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID parkingId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant start,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant end,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String paymentMode,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long totalAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<PaymentLine> payments) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getAdminReservation")
    public Response get(@PathVariable UUID id) {
        var reservation = reservations
                .findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        return new Response(
                reservation.getReference(),
                reservation.getStatus().name(),
                service.titleOf(reservation.getListingId()),
                reservation.getParkingId(),
                reservation.getStartAt(),
                reservation.getEndAt(),
                reservation.getPaymentMode().name(),
                reservation.getTotalAmount(),
                payments.adminViews(TransactionType.LOCATION, id).stream()
                        .map(payment -> new PaymentLine(
                                payment.reference(),
                                payment.purpose(),
                                payment.status().name(),
                                payment.amount(),
                                payment.receivedAmount(),
                                payment.clientConfirmed(),
                                payment.receiptRejected()))
                        .toList());
    }
}
