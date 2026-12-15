package sn.parkimarket.user.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Pièce d'identité ou permis d'un client, privée. Une pièce remplacée est conservée, marquée supprimée (RG-05). */
@Entity
@Table(name = "identity_documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class IdentityDocument extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private IdentityDocumentType type;

    /** Numéro de la pièce : jamais exposé en entier (SEC-10). */
    @Column(updatable = false)
    private String number;

    @Column(nullable = false, updatable = false)
    private String publicId;

    @Column(nullable = false, updatable = false)
    private String contentType;

    private LocalDate expiresOn;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IdentityStatus status = IdentityStatus.EN_ATTENTE;

    private String rejectionReason;
    private Instant reviewedAt;
    private UUID reviewedBy;
    private UUID reviewedAtParkingId;
    private Instant deletedAt;

    public IdentityDocument(
            UUID userId,
            IdentityDocumentType type,
            String number,
            String publicId,
            String contentType,
            LocalDate expiresOn) {
        this.userId = userId;
        this.type = type;
        this.number = number;
        this.publicId = publicId;
        this.contentType = contentType;
        this.expiresOn = expiresOn;
    }

    /** @param parkingId établissement qui valide au guichet, {@code null} pour l'administrateur */
    public void approve(UUID reviewer, UUID parkingId, Instant when) {
        decide(IdentityStatus.VALIDE, null, reviewer, parkingId, when);
    }

    public void reject(String reason, UUID reviewer, Instant when) {
        decide(IdentityStatus.REFUSE, reason, reviewer, null, when);
    }

    private void decide(IdentityStatus next, String reason, UUID reviewer, UUID parkingId, Instant when) {
        if (status != IdentityStatus.EN_ATTENTE || deletedAt != null) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + next);
        }
        this.status = next;
        this.rejectionReason = reason;
        this.reviewedBy = reviewer;
        this.reviewedAtParkingId = parkingId;
        this.reviewedAt = when;
    }

    public void replace(Instant when) {
        this.deletedAt = when;
    }

    /**
     * Utilisable pour louer : validée, non périmée à cette date, et validée par l'administrateur (valable partout) ou
     * au guichet de cet établissement (valable chez lui seulement).
     *
     * @param parkingId établissement concerné, {@code null} pour la plateforme entière
     */
    public boolean isValidFor(LocalDate date, UUID parkingId) {
        return deletedAt == null
                && status == IdentityStatus.VALIDE
                && (expiresOn == null || !expiresOn.isBefore(date))
                && (reviewedAtParkingId == null || reviewedAtParkingId.equals(parkingId));
    }
}
