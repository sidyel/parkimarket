package sn.parkimarket.rental.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/**
 * Réservation de location (10.3). Les montants, la marge de préparation et le taux de commission sont figés à
 * la création : un changement de prix, de marge ou de taux ne touche jamais une réservation existante.
 */
@Entity
@Table(name = "reservations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Reservation extends BaseEntity {

    /** Tout ce qu'il faut pour créer une réservation, calculé par le service. */
    public record Draft(
            String reference,
            UUID clientId,
            UUID listingId,
            UUID vehicleId,
            UUID parkingId,
            Instant startAt,
            Instant endAt,
            int preparationMarginMinutes,
            int days,
            boolean withChauffeur,
            ReservationStatus status,
            PaymentMode paymentMode,
            long baseAmount,
            long chauffeurAmount,
            long optionsAmount,
            long discountAmount,
            long serviceFee,
            long totalAmount,
            long depositAmount,
            UUID commissionRateId,
            int commissionRateBp,
            List<ReservationOption> options,
            boolean createdByCounter) {}

    @Column(nullable = false, updatable = false)
    private String reference;

    @Column(nullable = false, updatable = false)
    private UUID clientId;

    @Column(nullable = false, updatable = false)
    private UUID listingId;

    @Column(nullable = false, updatable = false)
    private UUID vehicleId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private Instant startAt;

    @Column(nullable = false, updatable = false)
    private Instant endAt;

    /** Copiée de la politique de l'établissement à la création ; la colonne `period` l'utilise. */
    @Column(nullable = false, updatable = false)
    private int preparationMarginMinutes;

    @Column(nullable = false, updatable = false)
    private int days;

    @Column(nullable = false, updatable = false)
    private boolean withChauffeur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReservationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentMode paymentMode;

    @Column(nullable = false, updatable = false)
    private long baseAmount;

    @Column(nullable = false, updatable = false)
    private long chauffeurAmount;

    @Column(nullable = false, updatable = false)
    private long optionsAmount;

    @Column(nullable = false, updatable = false)
    private long discountAmount;

    @Column(nullable = false, updatable = false)
    private long serviceFee;

    @Column(nullable = false)
    private long extraFees;

    @Column(nullable = false, updatable = false)
    private long totalAmount;

    @Column(nullable = false, updatable = false)
    private long depositAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DepositStatus depositStatus = DepositStatus.NON_PERCUE;

    @Column(nullable = false, updatable = false)
    private UUID commissionRateId;

    @Column(nullable = false, updatable = false)
    private int commissionRateBp;

    @ElementCollection
    @CollectionTable(name = "reservation_options", joinColumns = @JoinColumn(name = "reservation_id"))
    @OrderColumn(name = "position")
    private List<ReservationOption> options = new ArrayList<>();

    private Instant cancelledAt;

    private String cancelReason;

    @Column(nullable = false, updatable = false)
    private boolean createdByCounter;

    public Reservation(Draft draft) {
        this.reference = draft.reference();
        this.clientId = draft.clientId();
        this.listingId = draft.listingId();
        this.vehicleId = draft.vehicleId();
        this.parkingId = draft.parkingId();
        this.startAt = draft.startAt();
        this.endAt = draft.endAt();
        this.preparationMarginMinutes = draft.preparationMarginMinutes();
        this.days = draft.days();
        this.withChauffeur = draft.withChauffeur();
        this.status = draft.status();
        this.paymentMode = draft.paymentMode();
        this.baseAmount = draft.baseAmount();
        this.chauffeurAmount = draft.chauffeurAmount();
        this.optionsAmount = draft.optionsAmount();
        this.discountAmount = draft.discountAmount();
        this.serviceFee = draft.serviceFee();
        this.totalAmount = draft.totalAmount();
        this.depositAmount = draft.depositAmount();
        this.commissionRateId = draft.commissionRateId();
        this.commissionRateBp = draft.commissionRateBp();
        this.options = new ArrayList<>(draft.options());
        this.createdByCounter = draft.createdByCounter();
    }

    /** Fin de la période bloquée : la fin prévue plus la marge de préparation. */
    public Instant blockedUntil() {
        return endAt.plusSeconds(preparationMarginMinutes * 60L);
    }
}
