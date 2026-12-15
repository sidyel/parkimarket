package sn.parkimarket.payment.domain;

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
 * Paiement en ligne d'une transaction (10.4). Le montant est figé à la création ; chaque changement de statut passe
 * par une méthode qui refuse les transitions absentes de la section 9.6.
 */
@Entity
@Table(name = "payments")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private String reference;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TransactionType transactionType;

    @Column(nullable = false, updatable = false)
    private UUID transactionId;

    @Column(nullable = false, updatable = false)
    private UUID payerId;

    @Column(updatable = false)
    private UUID parkingId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentPurpose purpose;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentMode mode;

    @Column(updatable = false)
    private String provider;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private PaymentChannel channel;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status = PaymentStatus.INITIE;

    private String providerRef;
    private String checkoutUrl;

    @Column(updatable = false)
    private String idempotencyKey;

    private Instant confirmedAt;

    public Payment(
            String reference,
            TransactionType transactionType,
            UUID transactionId,
            UUID payerId,
            UUID parkingId,
            PaymentPurpose purpose,
            String provider,
            PaymentChannel channel,
            long amount,
            String idempotencyKey) {
        this.reference = reference;
        this.transactionType = transactionType;
        this.transactionId = transactionId;
        this.payerId = payerId;
        this.parkingId = parkingId;
        this.purpose = purpose;
        this.mode = PaymentMode.EN_LIGNE;
        this.provider = provider;
        this.channel = channel;
        this.amount = amount;
        this.idempotencyKey = idempotencyKey;
    }

    public void started(String providerRef, String checkoutUrl) {
        this.providerRef = providerRef;
        this.checkoutUrl = checkoutUrl;
    }

    /** Confirmé par l'agrégateur. Un paiement annulé pour expiration peut encore aboutir : c'est le paiement tardif. */
    public void succeed(Instant when) {
        if (status != PaymentStatus.INITIE && status != PaymentStatus.ANNULE) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + PaymentStatus.SUCCES);
        }
        this.status = PaymentStatus.SUCCES;
        this.confirmedAt = when;
    }

    public void fail() {
        if (status != PaymentStatus.INITIE) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + PaymentStatus.ECHOUE);
        }
        this.status = PaymentStatus.ECHOUE;
    }

    /** Expiration ou remplacement par un nouveau paiement. */
    public void cancel() {
        if (status != PaymentStatus.INITIE) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + PaymentStatus.ANNULE);
        }
        this.status = PaymentStatus.ANNULE;
    }

    public void refunded() {
        if (status != PaymentStatus.SUCCES) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + PaymentStatus.REMBOURSE);
        }
        this.status = PaymentStatus.REMBOURSE;
    }
}
