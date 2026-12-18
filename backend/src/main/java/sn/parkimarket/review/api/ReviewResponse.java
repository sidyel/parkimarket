package sn.parkimarket.review.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.review.application.ReviewService;

/** Un avis tel que l'API le montre ; le nom de famille de l'auteur n'est jamais exposé. */
@Schema(name = "Review")
public record ReviewResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID parkingId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID listingId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "LOCATION ou VENTE")
        String transactionType,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID transactionId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "De 1 à 5")
        int rating,

        String comment,

        @Schema(description = "Prénom de l'auteur") String author,

        String ownerReply,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Encore modifiable par son auteur (RG-40)")
        boolean editable,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean hidden,

        String hiddenReason) {

    public static ReviewResponse of(ReviewService.Item item) {
        return new ReviewResponse(
                item.id(),
                item.parkingId(),
                item.listingId(),
                item.transactionType(),
                item.transactionId(),
                item.rating(),
                item.comment(),
                item.author(),
                item.ownerReply(),
                item.createdAt(),
                item.editable(),
                item.hidden(),
                item.hiddenReason());
    }
}
