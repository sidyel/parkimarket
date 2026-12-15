package sn.parkimarket.payment.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Remboursement d'un paiement (10.4). */
@Entity
@Table(name = "refunds")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Refund extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID paymentId;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Column(nullable = false, updatable = false)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private RefundStatus status = RefundStatus.DEMANDE;

    private String providerRef;

    /** {@code null} : remboursement automatique du système. */
    @Column(updatable = false)
    private UUID requestedBy;

    public Refund(UUID paymentId, long amount, String reason, UUID requestedBy) {
        this.paymentId = paymentId;
        this.amount = amount;
        this.reason = reason;
        this.requestedBy = requestedBy;
    }

    public void succeeded(String providerRef) {
        this.status = RefundStatus.REUSSI;
        this.providerRef = providerRef;
    }

    public void failed() {
        this.status = RefundStatus.ECHOUE;
    }
}
