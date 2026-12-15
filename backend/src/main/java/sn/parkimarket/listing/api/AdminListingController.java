package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.application.ListingReviewService;
import sn.parkimarket.listing.application.ListingViews.View;

/** F-ADM-20, F-ADM-02. */
@RestController
@RequestMapping("/api/v1/admin/listings")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminListings")
public class AdminListingController {

    private static final int SHOWN = 10;

    private final ListingReviewService reviews;
    private final ImageUrls images;

    @Schema(name = "ListingDecision")
    public record Decision(long version, @Size(max = 500) String reason) {}

    @Schema(name = "ListingReason")
    public record Reasoned(
            long version, @NotBlank @Size(max = 500) String reason) {}

    @Schema(name = "ListingInbox")
    public record Inbox(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long pendingCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<ListingResponse> pending,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long changeCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<ListingResponse> changes) {}

    @GetMapping(value = "/inbox", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getListingInbox")
    public Inbox inbox() {
        Page<View> pending = reviews.pending(SHOWN);
        Page<View> changes = reviews.changes(SHOWN);
        return new Inbox(
                pending.getTotalElements(),
                pending.map(this::view).getContent(),
                changes.getTotalElements(),
                changes.map(this::view).getContent());
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getAdminListing")
    public ListingResponse get(@PathVariable UUID id) {
        return view(reviews.get(id));
    }

    @PostMapping(value = "/{id}/approve", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "approveListing")
    public ListingResponse approve(
            @PathVariable UUID id,
            @Valid @RequestBody Decision body,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.approve(act(id, body.version(), http)));
    }

    @PostMapping(value = "/{id}/reject", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "rejectListing")
    public ListingResponse reject(
            @PathVariable UUID id,
            @Valid @RequestBody Reasoned body,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.reject(act(id, body.version(), http), body.reason()));
    }

    @PostMapping(value = "/{id}/request-correction", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "requestListingCorrection")
    public ListingResponse correction(
            @PathVariable UUID id,
            @Valid @RequestBody Reasoned body,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.requestCorrection(act(id, body.version(), http), body.reason()));
    }

    @PostMapping(value = "/{id}/approve-change", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "approveListingChange")
    public ListingResponse approveChange(
            @PathVariable UUID id,
            @Valid @RequestBody Decision body,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.approveChange(act(id, body.version(), http)));
    }

    @PostMapping(value = "/{id}/reject-change", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "rejectListingChange")
    public ListingResponse rejectChange(
            @PathVariable UUID id,
            @Valid @RequestBody Reasoned body,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.rejectChange(act(id, body.version(), http), body.reason()));
    }

    @PostMapping(value = "/{id}/suspend", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "suspendAdminListing")
    public ListingResponse suspend(
            @PathVariable UUID id,
            @Valid @RequestBody Reasoned body,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.suspend(act(id, body.version(), http), body.reason()));
    }

    @PostMapping(value = "/{id}/reactivate", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "reactivateListing")
    public ListingResponse reactivate(
            @PathVariable UUID id,
            @Valid @RequestBody Decision body,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.reactivate(act(id, body.version(), http)));
    }

    private static ListingReviewService.Act act(UUID id, long version, HttpServletRequest http) {
        return new ListingReviewService.Act(id, version, CurrentUser.id().orElseThrow(), http.getRemoteAddr());
    }

    private ListingResponse view(View view) {
        return ListingResponse.of(view, images);
    }
}
