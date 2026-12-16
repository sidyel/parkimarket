package sn.parkimarket.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Message d'un compte dans l'application (13.2) ; son centre d'affichage vient au lot 3 (F-CLI-55). */
@Entity
@Table(name = "notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false, updatable = false)
    private String type;

    @Column(nullable = false, updatable = false)
    private String title;

    @Column(nullable = false, updatable = false)
    private String body;

    private String link;

    @Column(nullable = false, updatable = false)
    private String channels;

    private Instant readAt;

    public void markRead(java.time.Instant when) {
        if (readAt == null) {
            readAt = when;
        }
    }

    public Notification(UUID userId, String type, String title, String body, String link, String channels) {
        this.userId = userId;
        this.type = type;
        this.title = title;
        this.body = body;
        this.link = link;
        this.channels = channels;
    }
}
