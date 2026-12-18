package sn.parkimarket.review.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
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
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.review.application.ReviewService;

/** F-PRO-60 : avis récents d'un établissement, et réponse. */
@RestController
@RequestMapping("/api/v1/owner/parkings/{parkingId}/reviews")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerReviews")
public class OwnerReviewController {

    private static final int LIMIT = 50;

    private final ReviewService reviews;

    @Schema(name = "ReviewReplyRequest")
    public record Reply(@Size(max = 1000) String text) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listParkingReviews")
    public List<ReviewResponse> list(@PathVariable UUID parkingId) {
        return reviews.recent(user(), parkingId, LIMIT).stream()
                .map(ReviewResponse::of)
                .toList();
    }

    @PostMapping(
            value = "/{id}/reply",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "replyToReview")
    public ReviewResponse reply(@PathVariable UUID parkingId, @PathVariable UUID id, @Valid @RequestBody Reply body) {
        return ReviewResponse.of(reviews.item(reviews.reply(user(), parkingId, id, body.text())));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
