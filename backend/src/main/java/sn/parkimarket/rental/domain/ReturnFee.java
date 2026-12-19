package sn.parkimarket.rental.domain;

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
 * F-PRO-33, RG-15 à RG-17 : les frais d'une location, figés au retour avec le taux de commission de la réservation.
 * Les dégâts n'entrent jamais dans la commission.
 */
@Entity
@Table(name = "return_fees")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReturnFee extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID reservationId;

    @Column(nullable = false, updatable = false)
    private long lateFee;

    @Column(nullable = false, updatable = false)
    private long kmFee;

    @Column(nullable = false, updatable = false)
    private long fuelFee;

    @Column(nullable = false, updatable = false)
    private long damagesFee;

    @Column(nullable = false, updatable = false)
    private int extraKm;

    @Column(nullable = false, updatable = false)
    private int lateMinutes;

    @Column(nullable = false, updatable = false)
    private int fuelGap;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ReturnFeeSettlement settlement;

    @Column(nullable = false, updatable = false)
    private long withheld;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReturnFeeStatus status;

    @Column(nullable = false, updatable = false)
    private int rateBp;

    private Instant paidAt;

    public ReturnFee(
            UUID reservationId,
            PricingService.ReturnFees fees,
            ReturnFeeSettlement settlement,
            long withheld,
            int rateBp,
            Instant now) {
        this.reservationId = reservationId;
        this.lateFee = fees.late();
        this.kmFee = fees.km();
        this.fuelFee = fees.fuel();
        this.damagesFee = fees.damages();
        this.extraKm = fees.extraKm();
        this.lateMinutes = fees.lateMinutes();
        this.fuelGap = fees.fuelGap();
        this.settlement = settlement;
        this.withheld = withheld;
        this.rateBp = rateBp;
        this.status = settlement == ReturnFeeSettlement.EN_LIGNE ? ReturnFeeStatus.A_PAYER : ReturnFeeStatus.REGLE;
        this.paidAt = status == ReturnFeeStatus.REGLE ? now : null;
    }

    public long commissionable() {
        return lateFee + kmFee + fuelFee;
    }

    public long total() {
        return commissionable() + damagesFee;
    }

    /** Le client a payé en ligne. */
    public void paid(Instant now) {
        if (status != ReturnFeeStatus.A_PAYER) {
            throw new IllegalStateException("Frais déjà réglés");
        }
        this.status = ReturnFeeStatus.REGLE;
        this.paidAt = now;
    }
}
