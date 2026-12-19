package sn.parkimarket.rental.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import sn.parkimarket.common.persistence.BaseEntity;

/**
 * F-PRO-32, F-PRO-33, F-CLI-28 : constat du véhicule à la remise ou au retour. Le client le signe (case à cocher et
 * code), sans que cela bloque la location : sans signature, il reste « non signé ».
 */
@Entity
@Table(name = "inspections")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Inspection extends BaseEntity {

    public static final int MAX_FUEL = 8;

    @Column(nullable = false, updatable = false)
    private UUID reservationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private InspectionType type;

    @Column(nullable = false)
    private int mileage;

    @Column(nullable = false)
    private int fuelLevel;

    private String notes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private List<String> damages;

    @Column(nullable = false, updatable = false)
    private UUID performedBy;

    @Column(nullable = false, updatable = false)
    private Instant performedAt;

    @Column(nullable = false, updatable = false)
    private Instant signUntil;

    private Instant signedAt;

    @Column(length = 1000)
    private String clientComment;

    public Inspection(
            UUID reservationId,
            InspectionType type,
            int mileage,
            int fuelLevel,
            String notes,
            List<String> damages,
            UUID performedBy,
            Instant performedAt,
            Instant signUntil) {
        if (mileage < 0 || fuelLevel < 0 || fuelLevel > MAX_FUEL) {
            throw new IllegalArgumentException("Kilométrage ou carburant invalide");
        }
        this.reservationId = reservationId;
        this.type = type;
        this.mileage = mileage;
        this.fuelLevel = fuelLevel;
        this.notes = notes;
        this.damages = List.copyOf(damages);
        this.performedBy = performedBy;
        this.performedAt = performedAt;
        this.signUntil = signUntil;
    }

    public boolean isSigned() {
        return signedAt != null;
    }

    /** Le client peut encore signer : pas déjà fait, et dans le délai. */
    public boolean canBeSigned(Instant now) {
        return signedAt == null && !now.isAfter(signUntil);
    }

    /** Signature ; le commentaire de désaccord du client est facultatif et reste visible de l'établissement. */
    public void sign(Instant now, String comment) {
        if (!canBeSigned(now)) {
            throw new IllegalStateException("État des lieux non signable");
        }
        this.signedAt = now;
        this.clientComment = comment == null || comment.isBlank() ? null : comment.strip();
    }
}
