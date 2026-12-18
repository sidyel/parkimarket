package sn.parkimarket.report.domain;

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

/** F-CLI-53, F-ADM-22 : un signalement, ouvert puis traité avec une décision et une note. */
@Entity
@Table(name = "reports")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Report extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID reporterId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ReportTarget targetType;

    @Column(nullable = false, updatable = false)
    private UUID targetId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ReportReason reason;

    private String details;

    @Column(nullable = false)
    private String status = "OUVERT";

    private UUID handledBy;
    private String handledNote;
    private String decision;
    private Instant handledAt;

    public Report(UUID reporterId, ReportTarget targetType, UUID targetId, ReportReason reason, String details) {
        this.reporterId = reporterId;
        this.targetType = targetType;
        this.targetId = targetId;
        this.reason = reason;
        this.details = details == null || details.isBlank() ? null : details.strip();
    }

    public boolean isOpen() {
        return "OUVERT".equals(status);
    }

    public void handle(UUID admin, String decision, String note, Instant now) {
        if (!isOpen()) {
            throw new IllegalStateException("Déjà traité");
        }
        this.status = "TRAITE";
        this.handledBy = admin;
        this.decision = decision;
        this.handledNote = note == null || note.isBlank() ? null : note.strip();
        this.handledAt = now;
    }
}
