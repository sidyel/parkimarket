package sn.parkimarket.vehicle.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Photo d'un véhicule ; la première position est la principale (F-PRO-11). */
@Entity
@Table(name = "vehicle_photos")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VehiclePhoto extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID vehicleId;

    @Column(nullable = false, updatable = false)
    private String publicId;

    @Column(nullable = false)
    private int position;

    private Instant deletedAt;

    public VehiclePhoto(UUID vehicleId, String publicId, int position) {
        this.vehicleId = vehicleId;
        this.publicId = publicId;
        this.position = position;
    }

    public void moveTo(int newPosition) {
        this.position = newPosition;
    }

    public void delete(Instant when) {
        this.deletedAt = when;
    }
}
