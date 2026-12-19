package sn.parkimarket.rental.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Pièce jointe privée d'un litige (F-CLI-54). */
@Entity
@Table(name = "rental_dispute_files")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RentalDisputeFile extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID disputeId;

    @Column(nullable = false, updatable = false)
    private String fileId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private DisputeSide author;

    @Column(nullable = false)
    private int position;

    public RentalDisputeFile(UUID disputeId, String fileId, DisputeSide author, int position) {
        this.disputeId = disputeId;
        this.fileId = fileId;
        this.author = author;
        this.position = position;
    }
}
