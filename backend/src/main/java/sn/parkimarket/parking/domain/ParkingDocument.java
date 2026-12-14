package sn.parkimarket.parking.domain;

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

/** Pièce du dossier, privée. Une pièce remplacée est conservée, marquée supprimée (RG-05). */
@Entity
@Table(name = "parking_documents")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParkingDocument extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private DocumentType type;

    @Column(nullable = false, updatable = false)
    private String publicId;

    @Column(nullable = false, updatable = false)
    private String contentType;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DocumentStatus status = DocumentStatus.EN_ATTENTE;

    private Instant deletedAt;

    public ParkingDocument(UUID parkingId, DocumentType type, String publicId, String contentType) {
        this.parkingId = parkingId;
        this.type = type;
        this.publicId = publicId;
        this.contentType = contentType;
    }

    /** La validation de l'établissement accepte ses pièces. */
    public void accept() {
        this.status = DocumentStatus.VALIDE;
    }

    public void replace(Instant when) {
        this.deletedAt = when;
    }
}
