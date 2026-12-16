package sn.parkimarket.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Alerte « À traiter » de l'administrateur (F-ADM-02) : un paiement contesté, par exemple. */
@Entity
@Table(name = "admin_alerts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminAlert extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private String type;

    @Column(nullable = false, updatable = false)
    private String entityType;

    @Column(nullable = false, updatable = false)
    private UUID entityId;

    @Column(updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private String detail;

    private Instant resolvedAt;
    private UUID resolvedBy;

    public void resolve(UUID by, Instant when) {
        this.resolvedAt = when;
        this.resolvedBy = by;
    }

    public AdminAlert(String type, String entityType, UUID entityId, UUID parkingId, String detail) {
        this.type = type;
        this.entityType = entityType;
        this.entityId = entityId;
        this.parkingId = parkingId;
        this.detail = detail;
    }
}
