package sn.parkimarket.finance.domain;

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

/**
 * Règlement avec un propriétaire (F-ADM-33). Aucune colonne ne change après l'enregistrement (la base le refuse aussi) :
 * une erreur se corrige par un règlement inverse, qui renvoie au règlement annulé.
 */
@Entity
@Table(name = "settlements")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Settlement extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private SettlementDirection direction;

    @Column(nullable = false, updatable = false)
    private long amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private SettlementMethod method;

    @Column(updatable = false)
    private String reference;

    @Column(updatable = false)
    private String note;

    @Column(nullable = false, updatable = false)
    private long platformOwed;

    @Column(nullable = false, updatable = false)
    private long ownerOwed;

    @Column(updatable = false)
    private UUID reversesSettlementId;

    public Settlement(
            UUID ownerId,
            SettlementDirection direction,
            long amount,
            SettlementMethod method,
            String reference,
            String note,
            long platformOwed,
            long ownerOwed,
            UUID reversesSettlementId) {
        this.ownerId = ownerId;
        this.direction = direction;
        this.amount = amount;
        this.method = method;
        this.reference = reference;
        this.note = note;
        this.platformOwed = platformOwed;
        this.ownerOwed = ownerOwed;
        this.reversesSettlementId = reversesSettlementId;
    }
}
