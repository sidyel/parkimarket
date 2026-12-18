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
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.sale.application.OfferService;
import sn.parkimarket.sale.application.TestDriveService;

/** F-PRO-40 : demandes d'essai et offres de l'établissement, pour son propriétaire et ses gestionnaires (2.1, SEC-03). */
@RestController
@RequestMapping("/api/v1/owner/parkings/{parkingId}")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerSale")
public class OwnerSaleController {

    private final TestDriveService drives;
    private final OfferService offers;

    @Schema(name = "ProposeTestDriveDate")
    public record OtherDate(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant proposedAt) {}

    @Schema(name = "CounterOffer")
    public record Counter(
            @NotNull @Positive @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "FCFA")
            Long amount) {}

    @GetMapping(value = "/test-drives", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listParkingTestDrives")
    public List<SaleResponses.TestDrive> testDrives(@PathVariable UUID parkingId) {
        return drives.forParking(user(), parkingId).stream()
                .map(SaleResponses.TestDrive::of)
                .toList();
    }

    @PostMapping(value = "/test-drives/{id}/confirm", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "confirmTestDrive")
    public SaleResponses.TestDrive confirm(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return SaleResponses.TestDrive.of(drives.confirm(user(), parkingId, id));
    }

    @PostMapping(value = "/test-drives/{id}/refuse", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "refuseTestDrive")
    public SaleResponses.TestDrive refuse(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return SaleResponses.TestDrive.of(drives.refuse(user(), parkingId, id));
    }

    @PostMapping(
            value = "/test-drives/{id}/propose",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "proposeTestDriveDate")
    public SaleResponses.TestDrive propose(
            @PathVariable UUID parkingId, @PathVariable UUID id, @Valid @RequestBody OtherDate input) {
        return SaleResponses.TestDrive.of(drives.propose(user(), parkingId, id, input.proposedAt()));
    }

    @GetMapping(value = "/offers", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listParkingOffers")
    public List<SaleResponses.Offer> offers(@PathVariable UUID parkingId) {
        return offers.forParking(user(), parkingId).stream()
                .map(SaleResponses.Offer::of)
                .toList();
    }

    @PostMapping(value = "/offers/{id}/accept", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "acceptOffer")
    public SaleResponses.Offer accept(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return SaleResponses.Offer.of(offers.accept(user(), parkingId, id));
    }

    @PostMapping(value = "/offers/{id}/refuse", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "refuseOffer")
    public SaleResponses.Offer refuse2(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return SaleResponses.Offer.of(offers.refuse(user(), parkingId, id));
    }

    @PostMapping(
            value = "/offers/{id}/counter",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "counterOffer")
    public SaleResponses.Offer counter(
            @PathVariable UUID parkingId, @PathVariable UUID id, @Valid @RequestBody Counter input) {
        return SaleResponses.Offer.of(offers.counter(user(), parkingId, id, input.amount()));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
