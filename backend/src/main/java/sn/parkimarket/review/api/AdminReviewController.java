package sn.parkimarket.review.api;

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
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.review.application.ReviewService;

/** F-ADM-21 : masquer un avis abusif, avec motif. */
@RestController
@RequestMapping("/api/v1/admin/reviews")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminReviews")
public class AdminReviewController {

    private static final int LIMIT = 100;

    private final ReviewService reviews;

    @Schema(name = "ReviewHideRequest")
    public record Hide(
            @NotBlank @Size(max = 300) @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String reason) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listAdminReviews")
    public List<ReviewResponse> list(@RequestParam(defaultValue = "false") boolean hidden) {
        return reviews.forAdmin(hidden, LIMIT).stream().map(ReviewResponse::of).toList();
    }

    @PostMapping(
            value = "/{id}/hide",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "hideReview")
    public ReviewResponse hide(
            @PathVariable UUID id, @Valid @RequestBody Hide body, @Parameter(hidden = true) HttpServletRequest http) {
        return ReviewResponse.of(
                reviews.item(reviews.hide(CurrentUser.id().orElseThrow(), id, body.reason(), http.getRemoteAddr())));
    }

    @PostMapping(value = "/{id}/unhide", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "unhideReview")
    public ReviewResponse unhide(@PathVariable UUID id, @Parameter(hidden = true) HttpServletRequest http) {
        return ReviewResponse.of(
                reviews.item(reviews.unhide(CurrentUser.id().orElseThrow(), id, http.getRemoteAddr())));
    }
}
