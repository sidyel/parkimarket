package sn.parkimarket.spot.domain;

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

/** F-PRO-50, F-PRO-51 : une place numérotée, avec son type, sa taille et ses tarifs (FCFA, jamais de décimales). */
@Entity
@Table(name = "parking_spots")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ParkingSpot extends BaseEntity {

    /** Caractéristiques saisies ; au moins un tarif (F-PRO-51). */
    public record Details(
            String number, SpotType type, SpotSize size, Long pricePerHour, Long pricePerDay, Long pricePerMonth) {

        public Details {
            if (number == null || number.isBlank()) {
                throw new IllegalArgumentException("number");
            }
            if (pricePerHour == null && pricePerDay == null && pricePerMonth == null) {
                throw new IllegalArgumentException("price");
            }
            for (Long price : new Long[] {pricePerHour, pricePerDay, pricePerMonth}) {
                if (price != null && price <= 0) {
                    throw new IllegalArgumentException("price");
                }
            }
        }
    }

    @Column(nullable = false)
    private UUID zoneId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false)
    private String number;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SpotType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SpotSize size;

    private Long pricePerHour;
    private Long pricePerDay;
    private Long pricePerMonth;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SpotStatus status = SpotStatus.DISPONIBLE;

    private Instant deletedAt;

    public ParkingSpot(UUID parkingId, UUID zoneId, Details details) {
        this.parkingId = parkingId;
        this.zoneId = zoneId;
        apply(details);
    }

    public void update(UUID zoneId, Details details) {
        this.zoneId = zoneId;
        apply(details);
    }

    private void apply(Details details) {
        this.number = details.number().trim();
        this.type = details.type();
        this.size = details.size();
        this.pricePerHour = details.pricePerHour();
        this.pricePerDay = details.pricePerDay();
        this.pricePerMonth = details.pricePerMonth();
    }

    public void changeStatus(SpotStatus status) {
        this.status = status;
    }

    public void delete(Instant when) {
        this.deletedAt = when;
    }

    public boolean isOutOfService() {
        return status == SpotStatus.HORS_SERVICE;
    }
}
