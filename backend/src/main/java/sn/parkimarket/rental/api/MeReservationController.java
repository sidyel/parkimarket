package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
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
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.rental.application.ReservationService.NewReservation;
import sn.parkimarket.rental.domain.PaymentMode;

/**
 * Réservation d'une location avec paiement en ligne (F-CLI-20 à 26). Le paiement direct arrive avec l'étape suivante :
 * en attendant, seul le mode en ligne est accepté. Les heures sont celles de Dakar (RG-02).
 */
@RestController
@RequestMapping("/api/v1/me/reservations")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeReservations")
public class MeReservationController {

    private final ReservationService reservations;
    private final sn.parkimarket.rental.application.FundsReleaseService funds;
    private final sn.parkimarket.rental.application.ReservationCancellationService cancellation;
    private final sn.parkimarket.payment.application.PaymentService payments;
    private final sn.parkimarket.rental.application.NoShowService noShows;

    @Schema(name = "CreateReservationRequest")
    public record CreateRequest(
            @NotNull UUID listingId,

            @NotNull @Schema(description = "Heure de Dakar, sans fuseau")
            LocalDateTime start,

            @NotNull @Schema(description = "Heure de Dakar, sans fuseau")
            LocalDateTime end,

            boolean withChauffeur,

            @Schema(description = "Rangs des options de l'annonce choisies")
            List<Integer> optionPositions,

            @Schema(description = "Demandé sans chauffeur, une seule fois (RG-14)")
            LocalDate driverBirthDate,

            @Schema(description = "Demandé sans chauffeur, une seule fois (RG-14)")
            LocalDate licenseDate,

            @Schema(
                    description = "EN_LIGNE, ESPECES (paiement direct) ou MIXTE (acompte en ligne, solde direct) ;"
                            + " en ligne si omis et ouvert")
            PaymentMode paymentMode,

            @jakarta.validation.constraints.Size(max = 100) @Schema(description = "MKT-05 : source de la visite")
            String utmSource,

            @jakarta.validation.constraints.Size(max = 100) @Schema(description = "MKT-05 : campagne de la visite")
            String utmCampaign,

            @Schema(description = "MKT-10 : le client a accepté la publicité")
            Boolean adsConsent) {}

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createReservation", summary = "Réserve et attend le paiement en ligne")
    public ReservationResponse create(@Valid @RequestBody CreateRequest request) {
        return ReservationResponse.of(reservations.create(new NewReservation(
                user(),
                request.listingId(),
                request.start(),
                request.end(),
                request.withChauffeur(),
                request.optionPositions(),
                request.paymentMode(),
                request.driverBirthDate(),
                request.licenseDate(),
                null,
                new NewReservation.Attribution(
                        request.utmSource(), request.utmCampaign(), Boolean.TRUE.equals(request.adsConsent())))));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyReservations", summary = "Mes réservations, les plus récentes d'abord")
    public java.util.List<ReservationSummary> mine() {
        return reservations.mine(user()).stream()
                .map(reservation ->
                        ReservationSummary.of(reservation, reservations.titleOf(reservation.getListingId()), null))
                .toList();
    }

    @Schema(name = "ReservationQuote")
    public record QuoteResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int days,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long pricePerDay,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long rentalAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Jours facturés au prix de saison")
            int seasonDays,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long discountAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long chauffeurAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long optionsAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long totalAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Caution, payée à part")
            long deposit,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Modes ouverts à ce client")
            java.util.List<ModeOfferResponse> modes) {}

    @Schema(name = "PaymentModeOffer")
    public record ModeOfferResponse(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            PaymentMode mode,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long serviceFee,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "À payer en ligne maintenant")
            long onlineAmount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Acompte exigé, mode mixte")
            int depositPercent) {}

    @PostMapping(
            value = "/quote",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "quoteReservation", summary = "Prix exact et modes de paiement ouverts, sans réserver")
    public QuoteResponse quote(@Valid @RequestBody CreateRequest request) {
        var preview = reservations.preview(new NewReservation(
                user(),
                request.listingId(),
                request.start(),
                request.end(),
                request.withChauffeur(),
                request.optionPositions(),
                null));
        var quote = preview.quote();
        return new QuoteResponse(
                quote.days(),
                quote.pricePerDay(),
                quote.rentalAmount(),
                quote.seasonDays(),
                quote.discountAmount(),
                quote.chauffeurAmount(),
                quote.optionsAmount(),
                quote.totalAmount(),
                quote.deposit(),
                preview.modes().stream()
                        .map(offer -> new ModeOfferResponse(
                                offer.mode(), offer.serviceFee(), offer.onlineAmount(), offer.depositPercent()))
                        .toList());
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMyReservation")
    public ReservationResponse get(@PathVariable UUID id) {
        var reservation = reservations.own(user(), id);
        var question = payments.pendingCashQuestion(TransactionType.LOCATION, reservation.getId())
                .map(found -> new ReservationResponse.CashConfirmation(found.reference(), found.amount()))
                .orElse(null);
        return ReservationResponse.of(reservation, funds.fundsState(reservation), question);
    }

    @Schema(name = "CancelRequest")
    public record CancelRequest(
            @Schema(description = "Facultatif") @jakarta.validation.constraints.Size(max = 300)
            String reason) {}

    @Schema(name = "CancellationQuote")
    public record CancellationQuote(
            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Part remboursée des sommes payées en ligne")
            int refundPercent,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA")
            long refundAmount) {}

    @GetMapping(value = "/{id}/cancellation-quote", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getCancellationQuote", summary = "Ce que vous récupérez si vous annulez maintenant")
    public CancellationQuote quote(@PathVariable UUID id) {
        var quote = cancellation.quote(user(), id);
        return new CancellationQuote(quote.refundPercent(), quote.refundAmount());
    }

    @org.springframework.web.bind.annotation.PostMapping(
            value = "/{id}/cancel",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "cancelMyReservation")
    public ReservationResponse cancel(
            @PathVariable UUID id,
            @Valid @org.springframework.web.bind.annotation.RequestBody(required = false) CancelRequest request) {
        return ReservationResponse.of(
                cancellation.cancelByClient(user(), id, request == null ? null : request.reason()));
    }

    @org.springframework.web.bind.annotation.PostMapping(
            value = "/{id}/no-show-contest",
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "contestMyNoShow",
            summary = "Conteste une absence déclarée, avant l'heure limite : les fonds gardés restent bloqués")
    public ReservationResponse contestNoShow(@PathVariable UUID id) {
        return ReservationResponse.of(noShows.contest(user(), id));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
