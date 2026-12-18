package sn.parkimarket.review.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.parking.application.PublicParkingService;
import sn.parkimarket.review.application.ReviewService;

/** F-CLI-14, F-CLI-15, RG-41 : les avis visibles d'un établissement et sa note. */
@RestController
@RequestMapping("/api/v1/public/parkings/{slug}/reviews")
@RequiredArgsConstructor
@Tag(name = "PublicReviews")
public class PublicReviewController {

    private static final int LIMIT = 20;

    private final PublicParkingService parkings;
    private final ReviewService reviews;

    @Schema(name = "PublicReviews")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long count,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Moyenne des avis visibles, 0 sans avis")
            double average,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<ReviewResponse> items) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listPublicReviews")
    public Response list(@PathVariable String slug) {
        var parking = parkings.bySlug(slug).parking().getId();
        var summary = reviews.summary(parking);
        return new Response(
                summary.count(),
                summary.average(),
                reviews.visible(parking, LIMIT).stream().map(ReviewResponse::of).toList());
    }
}
