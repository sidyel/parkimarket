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
 * F-CLI-54, F-ADM-40 : litige sur une location. Le client ou l'établissement l'ouvre avec un motif et une description,
 * l'autre partie peut donner sa version, l'administrateur tranche (motif obligatoire).
 */
@Entity
@Table(name = "rental_disputes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class RentalDispute extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID reservationId;

    @Column(nullable = false, updatable = false)
    private UUID openedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private DisputeSide openedBySide;

    @Column(nullable = false, updatable = false)
    private String reason;

    @Column(nullable = false, updatable = false)
    private String description;

    private String response;
    private Instant respondedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DisputeStatus status = DisputeStatus.OUVERT;

    @Enumerated(EnumType.STRING)
    private DisputeDecision decision;

    private Long decisionAmount;
    private String decisionNote;
    private Instant decidedAt;

    @Column(nullable = false)
    private long debtAmount;

    /** RG-21 : commission rendue à l'établissement parce qu'il garde moins. */
    @Column(nullable = false)
    private long commissionCredit;

    public RentalDispute(UUID reservationId, UUID openedBy, DisputeSide side, String reason, String description) {
        this.reservationId = reservationId;
        this.openedBy = openedBy;
        this.openedBySide = side;
        this.reason = reason;
        this.description = description;
    }

    /** L'autre partie donne sa version, une seule fois. */
    public void respond(String text, Instant when) {
        if (status != DisputeStatus.OUVERT || response != null) {
            throw new IllegalStateException("Réponse refusée");
        }
        this.response = text;
        this.respondedAt = when;
    }

    /** Décision de l'administrateur. */
    public void decide(DisputeDecision decision, Long amount, String note, long debt, long credit, Instant when) {
        if (status != DisputeStatus.OUVERT) {
            throw new IllegalStateException("Litige déjà tranché");
        }
        this.status = DisputeStatus.TRANCHE;
        this.decision = decision;
        this.decisionAmount = amount;
        this.decisionNote = note;
        this.debtAmount = debt;
        this.commissionCredit = credit;
        this.decidedAt = when;
    }
}
