package sn.parkimarket.rental.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Période d'indisponibilité d'un véhicule : entretien, réparation (F-PRO-15). Elle bloque le calendrier. */
@Entity
@Table(name = "maintenance_periods")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MaintenancePeriod extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID vehicleId;

    @Column(nullable = false)
    private Instant startAt;

    @Column(nullable = false)
    private Instant endAt;

    private String reason;

    public MaintenancePeriod(UUID vehicleId, Instant startAt, Instant endAt, String reason) {
        this.vehicleId = vehicleId;
        change(startAt, endAt, reason);
    }

    public final void change(Instant startAt, Instant endAt, String reason) {
        this.startAt = startAt;
        this.endAt = endAt;
        this.reason = reason;
    }
}
