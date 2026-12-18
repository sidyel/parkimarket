package sn.parkimarket.sale.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;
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
import sn.parkimarket.sale.application.OfferService;
import sn.parkimarket.sale.application.TestDriveService;

/** F-CLI-31, F-CLI-32 : mes demandes d'essai et mes offres de prix. */
@RestController
@RequestMapping("/api/v1/me")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeSale")
public class MeSaleController {

    private final TestDriveService drives;
    private final OfferService offers;

    @Schema(name = "TestDriveRequest")
    public record TestDriveInput(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID listingId,

            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Date et heure souhaitées")
            Instant proposedAt) {}

    @Schema(name = "PriceOfferRequest")
    public record OfferInput(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID listingId,

            @NotNull @Positive @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA")
            Long amount) {}

    @GetMapping(value = "/test-drives", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyTestDrives")
    public List<SaleResponses.TestDrive> testDrives() {
        return drives.mine(user()).stream().map(SaleResponses.TestDrive::of).toList();
    }

    @PostMapping(
            value = "/test-drives",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "requestTestDrive", summary = "Demander un essai à une date et une heure")
    public SaleResponses.TestDrive request(@Valid @RequestBody TestDriveInput input) {
        return SaleResponses.TestDrive.of(drives.request(user(), input.listingId(), input.proposedAt()));
    }

    @PostMapping(value = "/test-drives/{id}/accept", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "acceptTestDriveOtherDate", summary = "Accepter l'autre date proposée")
    public SaleResponses.TestDrive accept(@PathVariable UUID id) {
        return SaleResponses.TestDrive.of(drives.acceptOtherDate(user(), id));
    }

    @PostMapping(value = "/test-drives/{id}/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "cancelTestDrive", summary = "Refuser l'autre date ou annuler la demande")
    public SaleResponses.TestDrive cancel(@PathVariable UUID id) {
        return SaleResponses.TestDrive.of(drives.refuseOtherDateOrCancel(user(), id));
    }

    @GetMapping(value = "/offers", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyOffers")
    public List<SaleResponses.Offer> offers() {
        return offers.mine(user()).stream().map(SaleResponses.Offer::of).toList();
    }

    @PostMapping(
            value = "/offers",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "makeOffer", summary = "Proposer un prix inférieur, si l'annonce est négociable")
    public SaleResponses.Offer offer(@Valid @RequestBody OfferInput input) {
        return SaleResponses.Offer.of(offers.offer(user(), input.listingId(), input.amount()));
    }

    @PostMapping(value = "/offers/{id}/accept", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "acceptCounterOffer")
    public SaleResponses.Offer acceptCounter(@PathVariable UUID id) {
        return SaleResponses.Offer.of(offers.acceptCounter(user(), id));
    }

    @PostMapping(value = "/offers/{id}/cancel", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "cancelOffer", summary = "Refuser la contre-offre ou retirer l'offre")
    public SaleResponses.Offer cancel2(@PathVariable UUID id) {
        return SaleResponses.Offer.of(offers.refuseOrCancel(user(), id));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
