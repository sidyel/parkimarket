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
 * F-CLI-27 : demande de prolongation d'une location en cours. Le supplément et la commission sont figés à la demande,
 * avec le tarif et le taux de la réservation ; toute transition passe par une méthode d'ici.
 */
@Entity
@Table(name = "reservation_extensions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReservationExtension extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID reservationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExtensionStatus status;

    @Column(nullable = false, updatable = false)
    private Instant previousEndAt;

    @Column(nullable = false, updatable = false)
    private Instant requestedEndAt;

    @Column(nullable = false, updatable = false)
    private int daysAfter;

    /** Prix de la durée totale moins le prix déjà fixé, jamais négatif (F-CLI-27). */
    @Column(nullable = false, updatable = false)
    private long supplement;

    @Column(nullable = false, updatable = false)
    private long commission;

    @Column(nullable = false, updatable = false)
    private int rateBp;

    /** Le supplément se paie en ligne (réservation en ligne, ou encaissement direct bloqué) plutôt qu'à l'établissement. */
    @Column(nullable = false, updatable = false)
    private boolean online;

    /** Réponse attendue avant cette heure : 12 h, ou la fin de la location si elle arrive avant. */
    @Column(nullable = false, updatable = false)
    private Instant answerBy;

    private Instant paymentExpiresAt;
    private Instant decidedAt;

    public ReservationExtension(
            UUID reservationId,
            Instant previousEndAt,
            Instant requestedEndAt,
            int daysAfter,
            long supplement,
            long commission,
            int rateBp,
            boolean online,
            Instant answerBy) {
        this.reservationId = reservationId;
        this.previousEndAt = previousEndAt;
        this.requestedEndAt = requestedEndAt;
        this.daysAfter = daysAfter;
        this.supplement = supplement;
        this.commission = commission;
        this.rateBp = rateBp;
        this.online = online;
        this.answerBy = answerBy;
        this.status = ExtensionStatus.DEMANDEE;
    }

    /** Un supplément à payer en ligne attend le paiement ; sinon (nul ou direct) la prolongation est en vigueur. */
    public boolean needsOnlinePayment() {
        return online && supplement > 0;
    }

    /** L'établissement accepte. @return vrai si le client doit encore payer */
    public boolean accept(Instant now, Instant paymentDeadline) {
        require(ExtensionStatus.DEMANDEE, "acceptée");
        this.decidedAt = now;
        if (needsOnlinePayment()) {
            this.status = ExtensionStatus.A_PAYER;
            this.paymentExpiresAt = paymentDeadline;
            return true;
        }
        this.status = ExtensionStatus.APPLIQUEE;
        return false;
    }

    public void refuse(Instant now) {
        require(ExtensionStatus.DEMANDEE, "refusée");
        this.status = ExtensionStatus.REFUSEE;
        this.decidedAt = now;
    }

    public void expireUnanswered(Instant now) {
        require(ExtensionStatus.DEMANDEE, "expirée");
        this.status = ExtensionStatus.EXPIREE;
        this.decidedAt = now;
    }

    /** Le paiement en ligne est arrivé à temps. */
    public void paid(Instant now) {
        require(ExtensionStatus.A_PAYER, "payée");
        this.status = ExtensionStatus.APPLIQUEE;
        this.decidedAt = now;
    }

    /** Le paiement arrive après le délai, mais la prolongation peut encore avoir lieu : elle est rétablie. */
    public void paidLate(Instant now) {
        require(ExtensionStatus.NON_PAYEE, "payée en retard");
        this.status = ExtensionStatus.APPLIQUEE;
        this.decidedAt = now;
    }

    /** Délai de paiement dépassé : l'ancienne date de fin revient. */
    public void unpaid(Instant now) {
        require(ExtensionStatus.A_PAYER, "non payée");
        this.status = ExtensionStatus.NON_PAYEE;
        this.decidedAt = now;
        this.paymentExpiresAt = null;
    }

    private void require(ExtensionStatus expected, String action) {
        if (status != expected) {
            throw new IllegalStateException("Transition refusée : " + status + " n'est pas " + action);
        }
    }
}
