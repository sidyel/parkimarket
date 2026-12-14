package sn.parkimarket.parking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

@Entity
@Table(name = "parking_photos")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParkingPhoto extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private String publicId;

    private Instant deletedAt;

    public ParkingPhoto(UUID parkingId, String publicId) {
        this.parkingId = parkingId;
        this.publicId = publicId;
    }

    public void delete(Instant when) {
        this.deletedAt = when;
    }
}
