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

    /** Moyen choisi ; pour un paiement direct, le moyen réel est connu à l'encaissement (espèces, Wave, virement). */
    @Enumerated(EnumType.STRING)
    private PaymentChannel channel;

    /** Fixé à la création ; seul l'encaissement direct attendu peut grandir, par une prolongation (F-CLI-27). */
    @Column(nullable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentStatus status = PaymentStatus.INITIE;

    private String providerRef;
    private String checkoutUrl;

    @Column(updatable = false)
    private String idempotencyKey;

    private Instant confirmedAt;

    /** Paiement direct (8.4) : montant réellement reçu, qui fait foi pour la commission. */
    private Long receivedAmount;

    private UUID receivedBy;
    private Instant receivedAt;

    /** Réponse du client à « Avez-vous bien payé X FCFA ? » ; vide tant qu'il n'a pas répondu. */
    private Boolean clientConfirmed;

    private Instant clientAnsweredAt;

    @Column(nullable = false)
    private boolean clientConfirmedAutomatically;

    /** Encaissement contesté puis jugé non reçu par l'administrateur : il ne compte plus dans les sommes reçues. */
    private Instant receiptRejectedAt;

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

    /** Paiement direct attendu à l'établissement (8.4, étape 1) : `EN_ATTENTE_ESPECES`. */
    public static Payment cashDue(
            String reference,
            TransactionType transactionType,
            UUID transactionId,
            UUID payerId,
            UUID parkingId,
            PaymentPurpose purpose,
            long amount) {
        Payment payment = new Payment(
                reference,
                transactionType,
                transactionId,
                payerId,
                parkingId,
                purpose,
                null,
                PaymentChannel.ESPECES,
                amount,
                null);
        payment.mode = PaymentMode.ESPECES;
        payment.status = PaymentStatus.EN_ATTENTE_ESPECES;
        return payment;
    }

    /** 8.4, étape 3 : « Espèces reçues », avec le montant réellement reçu. */
    public void collect(long received, PaymentChannel actualChannel, UUID by, Instant when) {
        if (status != PaymentStatus.EN_ATTENTE_ESPECES) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + PaymentStatus.ENCAISSE);
        }
        this.status = PaymentStatus.ENCAISSE;
        this.receivedAmount = received;
        this.channel = actualChannel;
        this.receivedBy = by;
        this.receivedAt = when;
    }

    /** F-CLI-27 : une prolongation acceptée ajoute son supplément à l'encaissement direct encore attendu. */
    public void increaseCashDue(long extra) {
        if (status != PaymentStatus.EN_ATTENTE_ESPECES) {
            throw new IllegalStateException("Transition refusée : " + status + " n'attend plus d'encaissement");
        }
        this.amount += extra;
    }

    /** Réservation refusée, expirée sans réponse ou client absent : plus rien à encaisser. */
    public void cancelCash() {
        if (status != PaymentStatus.EN_ATTENTE_ESPECES) {
            throw new IllegalStateException("Transition refusée : " + status + " vers " + PaymentStatus.ANNULE);
        }
        this.status = PaymentStatus.ANNULE;
    }

    /**
     * RG-21 : l'établissement annule la réservation et rend les espèces au client ; ce montant ne compte plus parmi
     * les sommes reçues.
     */
    public void cashReturned(Instant when) {
        if (status != PaymentStatus.ENCAISSE || receiptRejectedAt != null) {
            throw new IllegalStateException("Aucune somme encaissée à rendre");
        }
        this.receiptRejectedAt = when;
    }

    /** 8.4, étape 5 : le client confirme ou conteste ; sans réponse, la confirmation est automatique. */
    public void clientAnswered(boolean paid, boolean automatic, Instant when) {
        if (status != PaymentStatus.ENCAISSE || clientConfirmed != null) {
            throw new IllegalStateException("Ce paiement n'attend pas de réponse du client");
        }
        this.clientConfirmed = paid;
        this.clientConfirmedAutomatically = automatic;
        this.clientAnsweredAt = when;
    }

    /** 8.4 : après contestation, l'administrateur juge que rien n'a été reçu. */
    public void rejectReceipt(Instant when) {
        if (status != PaymentStatus.ENCAISSE || !Boolean.FALSE.equals(clientConfirmed) || receiptRejectedAt != null) {
            throw new IllegalStateException("Cet encaissement n'est pas contesté");
        }
        this.receiptRejectedAt = when;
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

    /** Un remboursement a abouti : total quand tout est rendu, partiel sinon (9.6). */
    public void refunded(boolean fully) {
        if (status != PaymentStatus.SUCCES && status != PaymentStatus.PARTIELLEMENT_REMBOURSE) {
            throw new IllegalStateException(
                    "Transition refusée : " + status + " vers " + (fully ? "REMBOURSE" : "PARTIELLEMENT_REMBOURSE"));
        }
        this.status = fully ? PaymentStatus.REMBOURSE : PaymentStatus.PARTIELLEMENT_REMBOURSE;
    }
}
