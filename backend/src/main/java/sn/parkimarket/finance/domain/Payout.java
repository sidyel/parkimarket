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

/** Reversement dû à un établissement après la libération des fonds (8.7). Le montant est figé à la création. */
@Entity
@Table(name = "payouts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payout extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private UUID ownerId;

    @Column(nullable = false, updatable = false)
    private String transactionType;

    @Column(nullable = false, updatable = false)
    private UUID transactionId;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PayoutStatus status = PayoutStatus.A_REVERSER;

    private UUID settlementId;

    @Column(nullable = false, updatable = false)
    private Instant releasedAt;

    public Payout(
            UUID parkingId, UUID ownerId, String transactionType, UUID transactionId, long amount, Instant releasedAt) {
        this.parkingId = parkingId;
        this.ownerId = ownerId;
        this.transactionType = transactionType;
        this.transactionId = transactionId;
        this.amount = amount;
        this.releasedAt = releasedAt;
    }

    /** Soldé par un règlement (F-ADM-33). */
    public void settle(UUID settlement) {
        if (status != PayoutStatus.A_REVERSER) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + PayoutStatus.REVERSE);
        }
        this.status = PayoutStatus.REVERSE;
        this.settlementId = settlement;
    }

    /** Règlement corrigé par un règlement inverse : le reversement redevient dû. */
    public void reopen() {
        if (status != PayoutStatus.REVERSE) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + PayoutStatus.A_REVERSER);
        }
        this.status = PayoutStatus.A_REVERSER;
        this.settlementId = null;
    }
}
