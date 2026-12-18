package sn.parkimarket.sale.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.sale.application.PurchaseService;

/** F-PRO-41, F-PRO-42 : les achats d'un établissement. */
@RestController
@RequestMapping("/api/v1/owner/parkings/{parkingId}")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerPurchase")
public class OwnerPurchaseController {

    private final PurchaseService purchases;
    private final ParkingAccess parkings;

    @Schema(name = "PurchaseConcludeRequest")
    public record Conclude(
            @Positive @Schema(description = "Prix final en FCFA ; celui du blocage si absent")
            Long finalPrice,

            @Schema(description = "Le client règle le solde en ligne (sinon en direct)")
            boolean online,

            @Schema(description = "Les locations à venir seront annulées (RG-32)")
            boolean cancelRentals) {}

    @Schema(name = "PurchaseDesistRequest")
    public record Desist(@Size(max = 300) String reason) {}

    @Schema(name = "AffectedRental")
    public record Affected(UUID id, String reference, Instant start, long cashToReturn) {}

    @Schema(name = "PurchaseHoldSetting")
    public record HoldSetting(
            @Positive @Schema(description = "Durée du blocage en heures ; vide pour reprendre celle de la plateforme")
            Integer hours) {}

    @GetMapping(value = "/purchases", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listParkingPurchases")
    public List<PurchaseResponse> list(@PathVariable UUID parkingId) {
        return PurchaseResponse.of(purchases, purchases.forParking(user(), parkingId), true);
    }

    @GetMapping(value = "/purchases/{id}/upcoming-rentals", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listRentalsCancelledBySale", summary = "Locations qu'une vente annulerait (RG-32)")
    public List<Affected> upcoming(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return purchases.upcomingRentals(user(), parkingId, id).stream()
                .map(a -> new Affected(a.id(), a.reference(), a.start(), a.cashToReturn()))
                .toList();
    }

    @PostMapping(
            value = "/purchases/{id}/conclude",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "concludeSale", summary = "Conclure la vente (F-PRO-42)")
    public PurchaseResponse conclude(
            @PathVariable UUID parkingId, @PathVariable UUID id, @Valid @RequestBody Conclude body) {
        return PurchaseResponse.of(
                purchases,
                purchases.conclude(user(), parkingId, id, body.finalPrice(), body.online(), body.cancelRentals()),
                true);
    }

    @PostMapping(value = "/purchases/{id}/cash-received", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "saleCashReceived", summary = "Solde reçu en direct")
    public PurchaseResponse cash(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return PurchaseResponse.of(purchases, purchases.cashReceived(user(), parkingId, id), true);
    }

    @PostMapping(value = "/purchases/{id}/handover", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "declareSaleHandover", summary = "Véhicule remis (F-PRO-41)")
    public PurchaseResponse handover(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return PurchaseResponse.of(purchases, purchases.declareHandover(user(), parkingId, id), true);
    }

    @PostMapping(
            value = "/purchases/{id}/desist",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "declareClientDesist", summary = "Déclarer le désistement du client (RG-31)")
    public PurchaseResponse desist(
            @PathVariable UUID parkingId, @PathVariable UUID id, @Valid @RequestBody Desist body) {
        return PurchaseResponse.of(purchases, purchases.desistByParking(user(), parkingId, id, body.reason()), true);
    }

    @GetMapping(value = "/purchase-hold", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getPurchaseHoldSetting")
    public HoldSetting hold(@PathVariable UUID parkingId) {
        parkings.require(user(), parkingId, false);
        return new HoldSetting(parkings.purchaseHoldHours(parkingId).orElse(null));
    }

    @PreAuthorize("hasRole('OWNER')")
    @PutMapping(
            value = "/purchase-hold",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "setPurchaseHoldSetting", summary = "Durée du blocage d'achat de l'établissement (RG-30)")
    public HoldSetting setHold(@PathVariable UUID parkingId, @Valid @RequestBody HoldSetting body) {
        parkings.requireOwner(user(), parkingId, true);
        parkings.changePurchaseHoldHours(parkingId, body.hours());
        return body;
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
