package sn.parkimarket.review.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** F-CLI-51 : l'avis d'un client sur une transaction terminée (RG-40). Masqué par l'administrateur, jamais effacé. */
@Entity
@Table(name = "reviews")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Review extends BaseEntity {

    public static final String BAD_RATING = "REVIEW_BAD_RATING";
    public static final String EDIT_CLOSED = "REVIEW_EDIT_CLOSED";

    @Column(nullable = false, updatable = false)
    private UUID authorId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private UUID listingId;

    @Column(nullable = false, updatable = false)
    private String transactionType;

    @Column(nullable = false, updatable = false)
    private UUID transactionId;

    @Column(nullable = false)
    private short rating;

    private String comment;
    private String ownerReply;
    private Instant ownerRepliedAt;

    @Column(nullable = false)
    private boolean hidden;

    private String hiddenReason;
    private UUID hiddenBy;
    private Instant hiddenAt;

    public Review(
            UUID authorId,
            UUID parkingId,
            UUID listingId,
            String transactionType,
            UUID transactionId,
            int rating,
            String comment) {
        this.authorId = authorId;
        this.parkingId = parkingId;
        this.listingId = listingId;
        this.transactionType = transactionType;
        this.transactionId = transactionId;
        this.rating = checked(rating);
        this.comment = clean(comment);
    }

    /** RG-40 : modifiable pendant la durée réglée, depuis le dépôt. */
    public void edit(int rating, String comment, Instant now, java.time.Duration window) {
        if (getCreatedAt() == null || now.isAfter(getCreatedAt().plus(window))) {
            throw new IllegalStateException(EDIT_CLOSED);
        }
        this.rating = checked(rating);
        this.comment = clean(comment);
    }

    /** L'établissement répond une fois, puis peut corriger sa réponse. */
    public void reply(String text, Instant now) {
        this.ownerReply = clean(text);
        this.ownerRepliedAt = this.ownerReply == null ? null : now;
    }

    /** F-ADM-21 : masqué avec motif obligatoire. */
    public void hide(String reason, UUID admin, Instant now) {
        if (reason == null || reason.isBlank()) {
            throw new IllegalArgumentException("Un motif est obligatoire.");
        }
        this.hidden = true;
        this.hiddenReason = reason.strip();
        this.hiddenBy = admin;
        this.hiddenAt = now;
    }

    public void unhide() {
        this.hidden = false;
        this.hiddenReason = null;
        this.hiddenBy = null;
        this.hiddenAt = null;
    }

    private static short checked(int rating) {
        if (rating < 1 || rating > 5) {
            throw new IllegalArgumentException(BAD_RATING);
        }
        return (short) rating;
    }

    private static String clean(String text) {
        return text == null || text.isBlank() ? null : text.strip();
    }
}
