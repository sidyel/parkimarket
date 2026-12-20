package sn.parkimarket.spot.domain;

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
import sn.parkimarket.rental.domain.PaymentMode;

/**
 * F-CLI-42 : abonnement mensuel d'une place. Chaque mois payé est une réservation « mois » ; le renouvellement est un
 * nouveau paiement du client, demandé 3 jours (réglable) avant l'échéance. Sans paiement à l'échéance, l'abonnement
 * se termine et la place est libérée.
 */
@Entity
@Table(name = "spot_subscriptions")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SpotSubscription extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID clientId;

    @Column(nullable = false, updatable = false)
    private UUID spotId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false)
    private String plateNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentMode paymentMode;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SubscriptionStatus status = SubscriptionStatus.ACTIVE;

    private Instant endedAt;

    public SpotSubscription(UUID clientId, UUID spotId, UUID parkingId, String plateNumber, PaymentMode paymentMode) {
        this.clientId = clientId;
        this.spotId = spotId;
        this.parkingId = parkingId;
        this.plateNumber = plateNumber;
        this.paymentMode = paymentMode;
    }

    public boolean isActive() {
        return status == SubscriptionStatus.ACTIVE;
    }

    public void end(Instant when) {
        if (status == SubscriptionStatus.ACTIVE) {
            this.status = SubscriptionStatus.TERMINEE;
            this.endedAt = when;
        }
    }
}
