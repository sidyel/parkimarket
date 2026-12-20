package sn.parkimarket.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** F-ADM-35 : le paiement direct d'un établissement est coupé ; seul l'état déjà notifié est gardé. */
@Entity
@Table(name = "cash_blocks")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CashBlock extends BaseEntity {

    /** Raison du blocage : la dette dépasse le plafond, ou elle est trop ancienne. */
    public enum Reason {
        MONTANT,
        ANCIENNETE
    }

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    @Column(nullable = false)
    private Reason reason;

    @Column(nullable = false, updatable = false)
    private Instant blockedAt;

    public CashBlock(UUID parkingId, Reason reason, Instant blockedAt) {
        this.parkingId = parkingId;
        this.reason = reason;
        this.blockedAt = blockedAt;
    }
}
