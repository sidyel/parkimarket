package sn.parkimarket.vehicle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Document privé d'un véhicule (F-PRO-12) ; une pièce remplacée est conservée (RG-05). */
@Entity
@Table(name = "vehicle_documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VehicleDocument extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private VehicleDocumentType type;

    @Column(nullable = false, updatable = false)
    private String publicId;

    @Column(nullable = false, updatable = false)
    private String contentType;

    private LocalDate expiresAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VehicleDocumentStatus status = VehicleDocumentStatus.EN_ATTENTE;

    private String rejectionReason;
    private Instant deletedAt;

    public VehicleDocument(
            UUID vehicleId, VehicleDocumentType type, String publicId, String contentType, LocalDate expiresAt) {
        this.vehicleId = vehicleId;
        this.type = type;
        this.publicId = publicId;
        this.contentType = contentType;
        this.expiresAt = type.expires() ? expiresAt : null;
    }

    public void approve() {
        decide(VehicleDocumentStatus.VALIDE, null);
    }

    public void reject(String reason) {
        decide(VehicleDocumentStatus.REFUSE, reason);
    }

    public void replace(Instant when) {
        this.deletedAt = when;
    }

    /** Badge « documents vérifiés » : les trois pièces validées et non expirées à la date donnée. */
    public static boolean allVerified(Collection<VehicleDocument> current, LocalDate today) {
        return current.stream()
                        .filter(document -> document.status == VehicleDocumentStatus.VALIDE)
                        .filter(document -> document.expiresAt == null || !document.expiresAt.isBefore(today))
                        .map(VehicleDocument::getType)
                        .distinct()
                        .count()
                == VehicleDocumentType.values().length;
    }

    private void decide(VehicleDocumentStatus next, String reason) {
        if (status != VehicleDocumentStatus.EN_ATTENTE) {
            throw new IllegalStateException("Document déjà contrôlé");
        }
        this.status = next;
        this.rejectionReason = reason;
    }
}
