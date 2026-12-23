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
 * F-CLI-41, F-PRO-53 : la réservation d'une place. Toute transition passe par une méthode du domaine qui refuse les
 * transitions absentes du cycle de vie. Montants en FCFA ; taux de commission figé à la création.
 */
@Entity
@Table(name = "spot_bookings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class SpotBooking extends BaseEntity {

    /** Les valeurs figées à la création. */
    public record Draft(
            String reference,
            UUID clientId,
            UUID spotId,
            UUID parkingId,
            UUID subscriptionId,
            String plateNumber,
            SpotUnit unit,
            int quantity,
            Instant startAt,
            Instant endAt,
            SpotBookingStatus status,
            PaymentMode paymentMode,
            long unitPrice,
            long totalAmount,
            long onlineAmount,
            UUID commissionRateId,
            int commissionRateBp,
            Instant paymentExpiresAt,
            Integer cancellationWindowHours,
            Integer cancellationBeforePercent,
            Integer cancellationAfterPercent) {}

    @Column(nullable = false, updatable = false)
    private String reference;

    @Column(nullable = false, updatable = false)
    private UUID clientId;

    @Column(nullable = false, updatable = false)
    private UUID spotId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    private UUID subscriptionId;

    @Column(nullable = false)
    private String plateNumber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private SpotUnit unit;

    @Column(nullable = false, updatable = false)
    private int quantity;

    @Column(nullable = false, updatable = false)
    private Instant startAt;

    @Column(nullable = false, updatable = false)
    private Instant endAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SpotBookingStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentMode paymentMode;

    @Column(nullable = false, updatable = false)
    private long unitPrice;

    @Column(nullable = false, updatable = false)
    private long totalAmount;

    @Column(nullable = false, updatable = false)
    private long onlineAmount;

    @Column(updatable = false)
    private UUID commissionRateId;

    @Column(nullable = false, updatable = false)
    private int commissionRateBp;

    private Instant paymentExpiresAt;

    @Column(updatable = false)
    private Integer cancellationWindowHours;

    @Column(updatable = false)
    private Integer cancellationBeforePercent;

    @Column(updatable = false)
    private Integer cancellationAfterPercent;

    private String qrToken;
    private Instant enteredAt;
    private Instant exitedAt;

    /** 8.5 : heure à laquelle un encaissement direct manquant est signalé ; vide une fois contrôlé. */
    private Instant uncollectedAlertAt;

    @Column(nullable = false)
    private int overstayHours;

    @Column(nullable = false)
    private long overstayAmount;

    private Instant cancelledAt;
    private Instant remindedAt;

    public SpotBooking(Draft draft) {
        this.reference = draft.reference();
        this.clientId = draft.clientId();
        this.spotId = draft.spotId();
        this.parkingId = draft.parkingId();
        this.subscriptionId = draft.subscriptionId();
        this.plateNumber = draft.plateNumber();
        this.unit = draft.unit();
        this.quantity = draft.quantity();
        this.startAt = draft.startAt();
        this.endAt = draft.endAt();
        this.status = draft.status();
        this.paymentMode = draft.paymentMode();
        this.unitPrice = draft.unitPrice();
        this.totalAmount = draft.totalAmount();
        this.onlineAmount = draft.onlineAmount();
        this.commissionRateId = draft.commissionRateId();
        this.commissionRateBp = draft.commissionRateBp();
        this.paymentExpiresAt = draft.paymentExpiresAt();
        this.cancellationWindowHours = draft.cancellationWindowHours();
        this.cancellationBeforePercent = draft.cancellationBeforePercent();
        this.cancellationAfterPercent = draft.cancellationAfterPercent();
    }

    /** Montant de l'acompte en ligne d'un paiement mixte ; zéro sinon. */
    public long depositPart() {
        return paymentMode == PaymentMode.MIXTE ? onlineAmount : 0;
    }

    /** Base de la commission : le prix de la place, hors dépassement (facturé à part, payé sur place). */
    public long commissionBase() {
        return totalAmount;
    }

    /** Paiement reçu : en ligne (webhook) ou espèces encaissées pour un renouvellement. */
    public void markPaid() {
        require(status == SpotBookingStatus.EN_ATTENTE_PAIEMENT);
        this.status = SpotBookingStatus.CONFIRMEE;
        this.paymentExpiresAt = null;
    }

    /** Délai de paiement dépassé ou paiement échoué. */
    public void expire() {
        require(status == SpotBookingStatus.EN_ATTENTE_PAIEMENT);
        this.status = SpotBookingStatus.EXPIREE;
    }

    /** Paiement arrivé après l'expiration, place encore libre. */
    public void reinstate() {
        require(status == SpotBookingStatus.EXPIREE && paymentExpiresAt != null);
        this.status = SpotBookingStatus.CONFIRMEE;
        this.paymentExpiresAt = null;
    }

    public void cancelByClient(Instant when) {
        require(status == SpotBookingStatus.EN_ATTENTE_PAIEMENT || status == SpotBookingStatus.CONFIRMEE);
        this.status = SpotBookingStatus.ANNULEE_CLIENT;
        this.cancelledAt = when;
    }

    public void cancelByParking(Instant when) {
        require(status == SpotBookingStatus.EN_ATTENTE_PAIEMENT || status == SpotBookingStatus.CONFIRMEE);
        this.status = SpotBookingStatus.ANNULEE_PARKING;
        this.cancelledAt = when;
    }

    /** F-PRO-53 : le véhicule entre. */
    public void enter(Instant when) {
        require(status == SpotBookingStatus.CONFIRMEE);
        this.status = SpotBookingStatus.EN_COURS;
        this.enteredAt = when;
    }

    /** F-PRO-53 : le véhicule sort ; le dépassement éventuel est enregistré, payé sur place. */
    public void exit(Instant when, int overstayHours, long overstayAmount) {
        require(status == SpotBookingStatus.EN_COURS);
        this.status = SpotBookingStatus.TERMINEE;
        this.exitedAt = when;
        this.overstayHours = overstayHours;
        this.overstayAmount = overstayAmount;
    }

    /** 8.5 : à la fin de la réservation, démarre le délai après lequel un encaissement manquant est signalé. */
    public void startUncollectedCountdown(Instant at) {
        require(status == SpotBookingStatus.TERMINEE);
        this.uncollectedAlertAt = at;
    }

    public void uncollectedChecked() {
        this.uncollectedAlertAt = null;
    }

    /** La période est finie sans entrée : la réservation se termine (les fonds sont libérés). */
    public void completeUnused() {
        require(status == SpotBookingStatus.CONFIRMEE);
        this.status = SpotBookingStatus.TERMINEE;
    }

    /** Le premier mois d'un abonnement est d'abord réservé comme toute place, puis rattaché. */
    public void attachTo(UUID subscriptionId) {
        require(this.subscriptionId == null);
        this.subscriptionId = subscriptionId;
    }

    public void qrToken(String token) {
        this.qrToken = token;
    }

    public void reminded(Instant when) {
        this.remindedAt = when;
    }

    public void changePlate(String plateNumber) {
        this.plateNumber = plateNumber;
    }

    private void require(boolean allowed) {
        if (!allowed) {
            throw new IllegalStateException("Transition refusée depuis " + status);
        }
    }
}
