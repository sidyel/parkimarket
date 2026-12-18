package sn.parkimarket.review.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.review.application.ReviewService;

/** F-CLI-51 : mes avis. */
@RestController
@RequestMapping("/api/v1/me/reviews")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeReviews")
public class MeReviewController {

    private final ReviewService reviews;

    @Schema(name = "ReviewRequest")
    public record Input(
            @NotNull @Pattern(regexp = "LOCATION|VENTE") @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String transactionType,

            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID transactionId,

            @NotNull @Min(1) @Max(5) @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Integer rating,

            @Size(max = 1000) String comment) {}

    @Schema(name = "ReviewChangeRequest")
    public record Change(
            @NotNull @Min(1) @Max(5) @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Integer rating,

            @Size(max = 1000) String comment) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyReviews")
    public List<ReviewResponse> mine() {
        return reviews.mine(user()).stream().map(ReviewResponse::of).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createReview", summary = "Donner son avis sur une transaction terminée (RG-40)")
    public ReviewResponse create(@Valid @RequestBody Input input) {
        var review =
                reviews.create(user(), input.transactionType(), input.transactionId(), input.rating(), input.comment());
        return ReviewResponse.of(reviews.item(review));
    }

    @PutMapping(
            value = "/{id}",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "editReview", summary = "Modifier son avis pendant 48 h (RG-40)")
    public ReviewResponse edit(@PathVariable UUID id, @Valid @RequestBody Change input) {
        return ReviewResponse.of(reviews.item(reviews.edit(user(), id, input.rating(), input.comment())));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
