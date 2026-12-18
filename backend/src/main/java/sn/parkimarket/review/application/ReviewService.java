package sn.parkimarket.review.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.review.domain.Review;
import sn.parkimarket.review.infrastructure.ReviewRepository;
import sn.parkimarket.user.application.UserService;

/** F-CLI-51, F-PRO-60, F-ADM-21, RG-40, RG-41 : les avis. */
@Service
@RequiredArgsConstructor
@Transactional
public class ReviewService {

    public static final String NOT_ELIGIBLE = "REVIEW_NOT_ELIGIBLE";
    public static final String TOO_LATE = "REVIEW_TOO_LATE";
    public static final String ALREADY_REVIEWED = "REVIEW_ALREADY_EXISTS";

    private final ReviewRepository reviews;
    private final List<ReviewableTransactions> transactions;
    private final ParkingAccess parkings;
    private final UserService users;
    private final SettingService settings;
    private final AuditService audit;
    private final Clock clock;

    /** RG-41 : nombre d'avis visibles et note moyenne arrondie au dixième. */
    public record Summary(long count, double average) {}

    /** @param author prénom seulement, pour ne pas exposer le nom complet */
    public record Item(
            UUID id,
            UUID parkingId,
            UUID listingId,
            String transactionType,
            UUID transactionId,
            int rating,
            String comment,
            String author,
            String ownerReply,
            java.time.Instant createdAt,
            boolean editable,
            boolean hidden,
            String hiddenReason) {}

    /** RG-40 : un avis par transaction terminée, dans les 30 jours. */
    public Review create(UUID authorId, String type, UUID transactionId, int rating, String comment) {
        var reviewable = transactions.stream()
                .filter(candidate -> candidate.type().equals(type))
                .findFirst()
                .flatMap(candidate -> candidate.finished(authorId, transactionId))
                .orElseThrow(() -> new ApiException(
                        HttpStatus.CONFLICT,
                        NOT_ELIGIBLE,
                        "Vous pourrez donner votre avis une fois la transaction terminée."));
        Duration deadline = Duration.ofDays(settings.getInt("reviews.deadline_days"));
        if (clock.instant().isAfter(reviewable.finishedAt().plus(deadline))) {
            throw new ApiException(HttpStatus.CONFLICT, TOO_LATE, "Le délai pour donner votre avis est passé.");
        }
        if (comment != null && comment.length() > settings.getInt("reviews.max_length")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Commentaire trop long.");
        }
        try {
            Review review = new Review(
                    authorId, reviewable.parkingId(), reviewable.listingId(), type, transactionId, rating, comment);
            return reviews.saveAndFlush(review);
        } catch (DataIntegrityViolationException ex) {
            throw new ApiException(HttpStatus.CONFLICT, ALREADY_REVIEWED, "Vous avez déjà donné votre avis.");
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Note de 1 à 5.");
        }
    }

    public Review edit(UUID authorId, UUID id, int rating, String comment) {
        Review review = reviews.findById(id)
                .filter(found -> found.getAuthorId().equals(authorId))
                .orElseThrow(ReviewService::notFound);
        try {
            review.edit(rating, comment, clock.instant(), Duration.ofHours(settings.getInt("reviews.edit_hours")));
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.CONFLICT, Review.EDIT_CLOSED, "Cet avis n'est plus modifiable.");
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Note de 1 à 5.");
        }
        return review;
    }

    /** F-PRO : l'établissement répond à un avis visible sur son parking. */
    public Review reply(UUID userId, UUID parkingId, UUID id, String text) {
        parkings.require(userId, parkingId, true);
        Review review = reviews.findById(id)
                .filter(found -> found.getParkingId().equals(parkingId))
                .orElseThrow(ReviewService::notFound);
        review.reply(text, clock.instant());
        return review;
    }

    /** F-ADM-21 : masque un avis abusif, avec motif. */
    public Review hide(UUID adminId, UUID id, String reason, String ip) {
        Review review = reviews.findById(id).orElseThrow(ReviewService::notFound);
        try {
            review.hide(reason, adminId, clock.instant());
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Un motif est obligatoire.");
        }
        audit.record("REVIEW_HIDDEN", "REVIEW", review.getId(), null, null, ip);
        return review;
    }

    public Review unhide(UUID adminId, UUID id, String ip) {
        Review review = reviews.findById(id).orElseThrow(ReviewService::notFound);
        review.unhide();
        audit.record("REVIEW_UNHIDDEN", "REVIEW", review.getId(), null, null, ip);
        return review;
    }

    // ----- lectures -----

    @Transactional(readOnly = true)
    public java.util.Optional<UUID> authorOf(UUID id) {
        return reviews.findById(id).map(Review::getAuthorId);
    }

    @Transactional(readOnly = true)
    public boolean exists(UUID id) {
        return reviews.existsById(id);
    }

    @Transactional(readOnly = true)
    public Summary summary(UUID parkingId) {
        return toSummary(reviews.summary(parkingId));
    }

    @Transactional(readOnly = true)
    public Summary listingSummary(UUID listingId) {
        return toSummary(reviews.listingSummary(listingId));
    }

    @Transactional(readOnly = true)
    public List<Item> visible(UUID parkingId, int limit) {
        return items(reviews.findByParkingIdAndHiddenFalseOrderByCreatedAtDesc(parkingId, PageRequest.of(0, limit)));
    }

    @Transactional(readOnly = true)
    public List<Item> visibleForListing(UUID listingId, int limit) {
        return items(reviews.findByListingIdAndHiddenFalseOrderByCreatedAtDesc(listingId, PageRequest.of(0, limit)));
    }

    /** F-PRO-60 : les avis récents d'un établissement. */
    @Transactional(readOnly = true)
    public List<Item> recent(UUID userId, UUID parkingId, int limit) {
        parkings.require(userId, parkingId, false);
        return items(reviews.findByParkingIdOrderByCreatedAtDesc(parkingId, PageRequest.of(0, limit)));
    }

    @Transactional(readOnly = true)
    public List<Item> mine(UUID authorId) {
        return items(reviews.findByAuthorIdOrderByCreatedAtDesc(authorId));
    }

    @Transactional(readOnly = true)
    public List<Item> forAdmin(boolean hidden, int limit) {
        return items(reviews.findByHiddenOrderByCreatedAtDesc(hidden, PageRequest.of(0, limit)));
    }

    public Item item(Review review) {
        return items(List.of(review)).get(0);
    }

    private List<Item> items(List<Review> found) {
        Map<UUID, String> names = users.displayNames(
                found.stream().map(Review::getAuthorId).distinct().toList());
        Duration window = Duration.ofHours(settings.getInt("reviews.edit_hours"));
        var now = clock.instant();
        return found.stream()
                .map(review -> new Item(
                        review.getId(),
                        review.getParkingId(),
                        review.getListingId(),
                        review.getTransactionType(),
                        review.getTransactionId(),
                        review.getRating(),
                        review.getComment(),
                        firstName(names.get(review.getAuthorId())),
                        review.getOwnerReply(),
                        review.getCreatedAt(),
                        review.getCreatedAt() != null
                                && !now.isAfter(review.getCreatedAt().plus(window)),
                        review.isHidden(),
                        review.getHiddenReason()))
                .toList();
    }

    private static String firstName(String displayName) {
        if (displayName == null || displayName.isBlank()) {
            return "";
        }
        return displayName.strip().split("\\s+")[0];
    }

    private static Summary toSummary(List<Object[]> row) {
        Object[] values = row.get(0);
        long count = ((Number) values[0]).longValue();
        double average = Math.round(((Number) values[1]).doubleValue() * 10) / 10.0;
        return new Summary(count, count == 0 ? 0 : average);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }
}
