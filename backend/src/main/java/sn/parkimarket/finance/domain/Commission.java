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
 * Commission d'une transaction (10.4). Taux, base et montant sont figés à la création ; seul le statut, ou le blocage
 * décidé quand le client conteste un encaissement, change ensuite.
 */
@Entity
@Table(name = "commissions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Commission extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private UUID ownerId;

    @Column(nullable = false, updatable = false)
    private String transactionType;

    @Column(nullable = false, updatable = false)
    private UUID transactionId;

    @Column(updatable = false)
    private UUID paymentId;

    @Column(nullable = false, updatable = false)
    private long baseAmount;

    @Column(nullable = false, updatable = false)
    private int rateBp;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private CommissionDirection direction;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private CommissionStatus status = CommissionStatus.A_REGLER;

    private Instant blockedAt;
    private String blockedReason;
    private UUID settlementId;

    public Commission(
            UUID parkingId,
            UUID ownerId,
            String transactionType,
            UUID transactionId,
            UUID paymentId,
            long baseAmount,
            int rateBp,
            long amount,
            CommissionDirection direction) {
        this.parkingId = parkingId;
        this.ownerId = ownerId;
        this.transactionType = transactionType;
        this.transactionId = transactionId;
        this.paymentId = paymentId;
        this.baseAmount = baseAmount;
        this.rateBp = rateBp;
        this.amount = amount;
        this.direction = direction;
    }

    public boolean isBlocked() {
        return blockedAt != null;
    }

    public void block(String reason, Instant when) {
        if (status != CommissionStatus.A_REGLER) {
            throw new IllegalStateException("Transition refusée : " + status + " ne peut plus être bloquée");
        }
        this.blockedAt = when;
        this.blockedReason = reason;
    }
}
