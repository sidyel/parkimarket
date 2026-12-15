package sn.parkimarket.finance.domain;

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

/**
 * Taux de commission pour une période (F-ADM-31). Sans établissement, c'est le taux par défaut. Rien ne
 * change dans un taux sauf sa fin : un changement de taux crée un nouveau taux (la base le garantit).
 */
@Entity
@Table(name = "commission_rates")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CommissionRate extends BaseEntity {

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private CommissionType transactionType;

    @Column(updatable = false)
    private UUID parkingId;

    /** En points de base : 1 000 = 10 %. */
    @Column(name = "rate_bp", nullable = false, updatable = false)
    private int rateBp;

    /** Plafond de la commission (vente), ou null. */
    @Column(updatable = false)
    private Long cap;

    @Column(nullable = false, updatable = false)
    private Instant validFrom;

    /** Exclue : le taux ne s'applique plus à partir de cet instant. Null tant qu'il est en vigueur. */
    private Instant validTo;

    public CommissionRate(CommissionType transactionType, UUID parkingId, int rateBp, Long cap, Instant validFrom) {
        this.transactionType = transactionType;
        this.parkingId = parkingId;
        this.rateBp = rateBp;
        this.cap = cap;
        this.validFrom = validFrom;
    }

    public boolean appliesAt(Instant at) {
        return !validFrom.isAfter(at) && (validTo == null || validTo.isAfter(at));
    }

    public void endAt(Instant end) {
        this.validTo = end;
    }
}
