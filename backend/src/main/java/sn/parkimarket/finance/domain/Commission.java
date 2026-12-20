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

    private Instant remindedAt;
    private String blockedReason;
    private UUID settlementId;

    /** COMMISSION, ou DETTE décidée par un litige. */
    @Column(nullable = false)
    private String kind = "COMMISSION";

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

    /** Dette décidée par un litige : due par l'établissement, sans base ni taux, déduite au règlement suivant. */
    public static Commission debt(
            UUID parkingId, UUID ownerId, String transactionType, UUID transactionId, long amount) {
        Commission commission = new Commission(
                parkingId,
                ownerId,
                transactionType,
                transactionId,
                null,
                0,
                0,
                amount,
                CommissionDirection.DUE_PAR_PROPRIETAIRE);
        commission.kind = "DETTE";
        return commission;
    }

    /**
     * RG-21 : ajustement négatif d'une commission déjà retenue, quand un remboursement réduit ce que l'établissement
     * garde. La somme des lignes retenues d'une transaction reste donc la commission due sur ce qui est gardé.
     */
    public static Commission adjustment(
            UUID parkingId, UUID ownerId, String transactionType, UUID transactionId, int rateBp, long reduction) {
        Commission commission = new Commission(
                parkingId,
                ownerId,
                transactionType,
                transactionId,
                null,
                0,
                rateBp,
                -reduction,
                CommissionDirection.RETENUE);
        commission.kind = "AJUSTEMENT";
        commission.status = CommissionStatus.REGLEE;
        return commission;
    }

    /**
     * RG-21 : crédit de l'établissement quand une commission déjà réglée est annulée. Ligne négative due par le
     * propriétaire : elle vient en déduction de ce qu'il doit, au règlement suivant.
     */
    public static Commission credit(
            UUID parkingId, UUID ownerId, String transactionType, UUID transactionId, long amount) {
        Commission commission = new Commission(
                parkingId,
                ownerId,
                transactionType,
                transactionId,
                null,
                0,
                0,
                -amount,
                CommissionDirection.DUE_PAR_PROPRIETAIRE);
        commission.kind = "AJUSTEMENT";
        return commission;
    }

    /** Commission retenue par la plateforme à la libération des fonds : déjà encaissée, donc réglée (8.7). */
    public static Commission retained(
            UUID parkingId,
            UUID ownerId,
            String transactionType,
            UUID transactionId,
            long baseAmount,
            int rateBp,
            long amount) {
        Commission commission = new Commission(
                parkingId,
                ownerId,
                transactionType,
                transactionId,
                null,
                baseAmount,
                rateBp,
                amount,
                CommissionDirection.RETENUE);
        commission.status = CommissionStatus.REGLEE;
        return commission;
    }

    /** Soldée par un règlement (F-ADM-33) : `A_REGLER` vers `REGLEE`. */
    public void settle(UUID settlement) {
        if (status != CommissionStatus.A_REGLER) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + CommissionStatus.REGLEE);
        }
        this.status = CommissionStatus.REGLEE;
        this.settlementId = settlement;
    }

    /** Règlement corrigé par un règlement inverse : la commission redevient due. */
    public void reopen() {
        if (status != CommissionStatus.REGLEE || settlementId == null) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + CommissionStatus.A_REGLER);
        }
        this.status = CommissionStatus.A_REGLER;
        this.settlementId = null;
    }

    public boolean isBlocked() {
        return blockedAt != null;
    }

    /** 13.2 : l'établissement a été relancé ; on ne le relance qu'une fois. */
    public void reminded(Instant when) {
        this.remindedAt = when;
    }

    /** 8.4 : l'administrateur confirme l'encaissement contesté ; la commission est de nouveau réclamée. */
    public void unblock() {
        if (status != CommissionStatus.A_REGLER || blockedAt == null) {
            throw new IllegalStateException("Transition refusée : cette commission n'est pas bloquée");
        }
        this.blockedAt = null;
        this.blockedReason = null;
    }

    /** 9.6 : la transaction est annulée ; une commission réglée se rouvre d'abord par un règlement inverse. */
    public void cancel() {
        if (status != CommissionStatus.A_REGLER) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + CommissionStatus.ANNULEE);
        }
        this.status = CommissionStatus.ANNULEE;
    }

    public void block(String reason, Instant when) {
        if (status != CommissionStatus.A_REGLER) {
            throw new IllegalStateException("Transition refusée : " + status + " ne peut plus être bloquée");
        }
        this.blockedAt = when;
        this.blockedReason = reason;
    }
}
