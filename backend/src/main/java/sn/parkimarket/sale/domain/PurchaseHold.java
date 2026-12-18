package sn.parkimarket.sale.domain;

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
 * F-CLI-33 à F-CLI-35 : une réservation d'achat, de son blocage à la libération des fonds. Montants en FCFA entiers,
 * taux et plafond de commission figés à la création (8.2). Toute transition passe par ces méthodes (9.6).
 */
@Entity
@Table(name = "purchase_holds")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PurchaseHold extends BaseEntity {

    public static final String BAD_STATE = "PURCHASE_BAD_STATE";
    public static final String BAD_PRICE = "PURCHASE_BAD_PRICE";

    @Column(nullable = false, updatable = false)
    private UUID clientId;

    @Column(nullable = false, updatable = false)
    private UUID listingId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private UUID vehicleId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PurchaseStatus status;

    @Column(nullable = false, updatable = false)
    private long listedPrice;

    @Column(nullable = false, updatable = false)
    private long price;

    private UUID offerId;

    @Column(nullable = false, updatable = false)
    private long depositAmount;

    private UUID commissionRateId;

    @Column(nullable = false, updatable = false)
    private int commissionRateBp;

    private Long commissionCap;

    private Instant termsAcceptedAt;
    private Instant paymentExpiresAt;
    private Instant blockedAt;
    private Instant expiresAt;
    private Instant remindedAt;
    private Long finalPrice;
    private String balanceMode;
    private Long balanceAmount;
    private Instant balancePaidAt;
    private Instant concludedAt;
    private Instant clientConfirmationDeadline;
    private Instant handoverDeclaredAt;
    private Instant releaseAt;
    private Instant keysConfirmedAt;
    private Instant disputedAt;
    private String disputeReason;
    private Instant fundsReleasedAt;
    private String desistBy;
    private Instant desistAt;
    private Instant contestUntil;
    private String depositOutcome;
    private String cancelReason;

    /** Taux et plafond de la commission de vente, figés. */
    public record Terms(UUID rateId, int rateBp, Long cap) {}

    public PurchaseHold(
            UUID clientId,
            UUID listingId,
            UUID parkingId,
            UUID vehicleId,
            long listedPrice,
            long price,
            UUID offerId,
            long depositAmount,
            Terms terms,
            Instant termsAcceptedAt) {
        if (price <= 0 || price > listedPrice) {
            throw new SaleException(BAD_PRICE, "Prix invalide.");
        }
        this.clientId = clientId;
        this.listingId = listingId;
        this.parkingId = parkingId;
        this.vehicleId = vehicleId;
        this.listedPrice = listedPrice;
        this.price = price;
        this.offerId = offerId;
        this.depositAmount = depositAmount;
        this.commissionRateId = terms.rateId();
        this.commissionRateBp = terms.rateBp();
        this.commissionCap = terms.cap();
        this.termsAcceptedAt = termsAcceptedAt;
        this.status = PurchaseStatus.ACOMPTE_EN_ATTENTE;
    }

    /** Sans acompte en ligne : le véhicule est tout de suite bloqué. */
    public void blockWithoutDeposit(Instant now, Instant until) {
        require(status == PurchaseStatus.ACOMPTE_EN_ATTENTE);
        block(now, until);
    }

    public void awaitDeposit(Instant paymentDeadline) {
        require(status == PurchaseStatus.ACOMPTE_EN_ATTENTE);
        this.paymentExpiresAt = paymentDeadline;
    }

    /** Acompte payé à temps. */
    public void deposited(Instant now, Instant until) {
        require(status == PurchaseStatus.ACOMPTE_EN_ATTENTE);
        block(now, until);
    }

    /** Acompte payé après le délai de paiement, véhicule resté libre : le blocage commence (choix validé 18/12/2026). */
    public boolean wasNeverBlocked() {
        return status == PurchaseStatus.EXPIREE && blockedAt == null;
    }

    public void reinstate(Instant now, Instant until) {
        require(wasNeverBlocked());
        this.status = PurchaseStatus.ACOMPTE_EN_ATTENTE;
        block(now, until);
    }

    private void block(Instant now, Instant until) {
        this.status = PurchaseStatus.BLOQUEE;
        this.blockedAt = now;
        this.expiresAt = until;
        this.paymentExpiresAt = null;
    }

    /** Fin du blocage sans conclusion (RG-31) ou paiement non abouti. */
    public void expire() {
        require(status.holds());
        this.status = PurchaseStatus.EXPIREE;
    }

    /** Annulation par le client (désistement), ou par l'établissement. */
    public void cancel(String by, String reason, Instant now) {
        require(status.holds());
        this.status = PurchaseStatus.ANNULEE;
        this.cancelReason = reason;
        this.desistBy = by;
        this.desistAt = now;
    }

    /** Le client s'est désisté : l'acompte reste à l'établissement (conditions acceptées, RG-31). */
    public void keepDeposit() {
        this.depositOutcome = "CONSERVE";
    }

    public void refundDeposit() {
        this.depositOutcome = "REMBOURSE";
    }

    /** L'établissement déclare le désistement : le client peut contester jusqu'à {@code until}. */
    public void awaitContest(Instant until) {
        this.depositOutcome = "EN_ATTENTE";
        this.contestUntil = until;
    }

    public void contestDesist(Instant now) {
        require(status == PurchaseStatus.ANNULEE && "EN_ATTENTE".equals(depositOutcome));
        if (contestUntil == null || !contestUntil.isAfter(now)) {
            throw new SaleException(BAD_STATE, "Le délai pour contester est passé.");
        }
        this.depositOutcome = "CONTESTE";
        this.status = PurchaseStatus.ANNULEE;
    }

    /** @param mode EN_LIGNE, DIRECT ou AUCUN (tout est déjà payé) ; balance : ce qui reste après l'acompte payé en ligne */
    public void conclude(long price, String mode, long balance, Instant now) {
        require(status == PurchaseStatus.BLOQUEE);
        if (price <= 0 || price < depositAmount) {
            throw new SaleException(BAD_PRICE, "Le prix final doit être positif et couvrir l'acompte.");
        }
        this.finalPrice = price;
        this.balanceMode = mode;
        this.balanceAmount = balance;
        if ("AUCUN".equals(mode)) {
            this.balancePaidAt = now;
        }
        this.concludedAt = now;
        this.status = PurchaseStatus.CONCLUE;
    }

    public void balancePaid(Instant now) {
        require(status == PurchaseStatus.CONCLUE && balancePaidAt == null);
        this.balancePaidAt = now;
    }

    public boolean balanceSettled() {
        return balancePaidAt != null;
    }

    /** 8.4 : le client a un délai pour dire s'il a bien payé le solde en direct. */
    public void awaitClientConfirmation(Instant deadline) {
        this.clientConfirmationDeadline = deadline;
    }

    public void clientConfirmationClosed() {
        this.clientConfirmationDeadline = null;
    }

    /** L'établissement déclare avoir remis le véhicule : les fonds se libéreront à {@code releaseAt} sans contestation. */
    public void declareHandover(Instant now, Instant releaseAt) {
        require(status == PurchaseStatus.CONCLUE && balancePaidAt != null && handoverDeclaredAt == null);
        this.handoverDeclaredAt = now;
        this.releaseAt = releaseAt;
    }

    public void confirmKeys(Instant now) {
        require(status == PurchaseStatus.CONCLUE && handoverDeclaredAt != null && disputedAt == null);
        this.keysConfirmedAt = now;
    }

    /** « Je conteste » : les fonds restent bloqués jusqu'à la décision de l'administrateur. */
    public void dispute(String reason, Instant now) {
        require(status == PurchaseStatus.CONCLUE && handoverDeclaredAt != null && fundsReleasedAt == null);
        this.disputedAt = now;
        this.disputeReason = reason;
    }

    public void fundsReleased(Instant now) {
        this.fundsReleasedAt = now;
    }

    public boolean releasable(Instant now) {
        return status == PurchaseStatus.CONCLUE
                && fundsReleasedAt == null
                && disputedAt == null
                && (keysConfirmedAt != null || releaseAt != null && !releaseAt.isAfter(now));
    }

    public void reminded(Instant now) {
        this.remindedAt = now;
    }

    private void require(boolean allowed) {
        if (!allowed) {
            throw new SaleException(BAD_STATE, "Cette action n'est pas possible dans l'état actuel de l'achat.");
        }
    }
}
