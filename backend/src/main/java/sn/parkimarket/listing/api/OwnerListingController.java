package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.ListingService;
import sn.parkimarket.listing.application.ListingViews.View;
import sn.parkimarket.listing.application.RentalPolicyService;
import sn.parkimarket.listing.domain.CancellationPolicy;
import sn.parkimarket.listing.domain.ListingType;

/** F-PRO-20, 21, 24 : les annonces du propriétaire. */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerListings")
public class OwnerListingController {

    private final ListingService listings;
    private final RentalPolicyService policies;
    private final ImageUrls images;

    @Schema(name = "NewListing")
    public record NewListing(
            @NotNull UUID vehicleId,
            @NotNull ListingType type,
            @NotNull @Valid ListingInput content) {}

    @Schema(name = "RentalPolicyInput")
    public record PolicyInput(
            @Min(0) Long deposit,
            @Min(18) @Max(99) Integer minDriverAge,
            @Min(0) @Max(60) Integer minLicenseYears,
            @Min(1) @Max(100_000) Integer kmIncludedPerDay,
            @Min(0) Long extraKmPrice,
            @Min(0) @Max(1440) Integer preparationMarginMinutes,
            CancellationPolicy cancellationPolicy,
            Boolean autoConfirm,
            @Min(0) @Max(50) Integer directDepositPercent,
            @Min(0) Long fuelPricePerEighth) {}

    @GetMapping(value = "/parkings/{pid}/listings", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listListings")
    public List<ListingResponse> list(@PathVariable UUID pid) {
        return listings.list(user(), pid).stream().map(this::view).toList();
    }

    @PostMapping(value = "/listings", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createListing")
    public ListingResponse create(@Valid @RequestBody NewListing request) {
        return view(listings.create(
                user(), request.vehicleId(), request.type(), request.content().toContent()));
    }

    @GetMapping(value = "/listings/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getListing")
    public ListingResponse get(@PathVariable UUID id) {
        return view(listings.get(user(), id));
    }

    @PutMapping(value = "/listings/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateListing")
    public ListingResponse update(@PathVariable UUID id, @Valid @RequestBody ListingInput input) {
        return view(listings.update(user(), id, input.toContent()));
    }

    @PostMapping(value = "/listings/{id}/submit", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "submitListing")
    public ListingResponse submit(@PathVariable UUID id) {
        return view(listings.submit(user(), id));
    }

    @PostMapping(value = "/listings/{id}/suspend", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "suspendListing")
    public ListingResponse suspend(@PathVariable UUID id) {
        return view(listings.suspend(user(), id));
    }

    @DeleteMapping("/listings/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "archiveListing")
    public void archive(@PathVariable UUID id) {
        listings.archive(user(), id);
    }

    @GetMapping(value = "/parkings/{pid}/rental-policy", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getRentalPolicy")
    @PreAuthorize("hasRole('OWNER')")
    public RentalPolicyService.Terms policy(@PathVariable UUID pid) {
        return policies.own(user(), pid);
    }

    @PutMapping(value = "/parkings/{pid}/rental-policy", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "saveRentalPolicy")
    @PreAuthorize("hasRole('OWNER')")
    public RentalPolicyService.Terms savePolicy(@PathVariable UUID pid, @Valid @RequestBody PolicyInput input) {
        return policies.save(
                user(),
                pid,
                input.deposit(),
                input.minDriverAge(),
                input.minLicenseYears(),
                input.kmIncludedPerDay(),
                input.extraKmPrice(),
                input.preparationMarginMinutes(),
                input.cancellationPolicy(),
                input.autoConfirm(),
                input.directDepositPercent(),
                input.fuelPricePerEighth());
    }

    private ListingResponse view(View view) {
        return ListingResponse.of(view, images);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
