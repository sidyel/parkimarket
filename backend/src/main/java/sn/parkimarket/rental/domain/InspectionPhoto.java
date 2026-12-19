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

/** Photo privée d'un état des lieux. */
@Entity
@Table(name = "inspection_photos")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class InspectionPhoto extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID inspectionId;

    @Column(nullable = false, updatable = false)
    private String fileId;

    private String angle;

    @Column(nullable = false, updatable = false)
    @Enumerated(EnumType.STRING)
    private InspectionAuthor author = InspectionAuthor.ETABLISSEMENT;

    @Column(nullable = false)
    private int position;

    public InspectionPhoto(UUID inspectionId, String fileId, int position, InspectionAuthor author) {
        this.author = author;
        this.inspectionId = inspectionId;
        this.fileId = fileId;
        this.position = position;
    }
}
