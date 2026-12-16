package sn.parkimarket.notification.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Préférences de canaux d'un utilisateur (13.2). L'application reste toujours active ; les messages de sécurité aussi. */
@Entity
@Table(name = "notification_preferences")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationPreference extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private boolean smsEnabled = true;

    @Column(nullable = false)
    private boolean emailEnabled = true;

    public NotificationPreference(UUID userId, boolean smsEnabled, boolean emailEnabled) {
        this.userId = userId;
        this.smsEnabled = smsEnabled;
        this.emailEnabled = emailEnabled;
    }

    public void change(boolean smsEnabled, boolean emailEnabled) {
        this.smsEnabled = smsEnabled;
        this.emailEnabled = emailEnabled;
    }
}
