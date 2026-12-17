package sn.parkimarket.messaging.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Le texte est conservé tel qu'écrit (litiges) ; les coordonnées sont masquées à l'affichage seulement. */
@Entity
@Table(name = "messages")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Message extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID conversationId;

    @Column(nullable = false, updatable = false)
    private UUID senderId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private Side senderSide;

    @Column(nullable = false, updatable = false)
    private String body;

    private UUID listingId;

    private UUID reservationId;

    private String attachmentId;

    private String attachmentName;

    private String attachmentType;

    private Instant readAt;

    public Message(
            UUID conversationId,
            UUID senderId,
            Side senderSide,
            String body,
            UUID listingId,
            UUID reservationId,
            String attachmentId,
            String attachmentName,
            String attachmentType) {
        this.conversationId = conversationId;
        this.senderId = senderId;
        this.senderSide = senderSide;
        this.body = body;
        this.listingId = listingId;
        this.reservationId = reservationId;
        this.attachmentId = attachmentId;
        this.attachmentName = attachmentName;
        this.attachmentType = attachmentType;
    }

    public boolean hasAttachment() {
        return attachmentId != null;
    }
}
