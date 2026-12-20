package sn.parkimarket.spot.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** F-PRO-50 : une zone d'un établissement (sous-sol, extérieur…). */
@Entity
@Table(name = "parking_zones")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParkingZone extends BaseEntity {

    /** Nom de la zone créée d'office quand l'établissement n'en précise pas. */
    public static final String DEFAULT_NAME = "Principale";

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false)
    private String name;

    public ParkingZone(UUID parkingId, String name) {
        this.parkingId = parkingId;
        this.name = name;
    }

    private java.time.Instant deletedAt;

    public void delete(java.time.Instant when) {
        this.deletedAt = when;
    }

    public void rename(String name) {
        this.name = name;
    }
}
