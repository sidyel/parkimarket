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
            Instant paymentExpiresAt,
            long onlineAmount,
            Instant confirmationDeadline,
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

    @Column(nullable = false)
    private Instant endAt;

    /** Copiée de la politique de l'établissement à la création ; la colonne `period` l'utilise. */
    @Column(nullable = false, updatable = false)
    private int preparationMarginMinutes;

    @Column(nullable = false)
    private int days;

    @Column(nullable = false, updatable = false)
    private boolean withChauffeur;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReservationStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private PaymentMode paymentMode;

    @Column(nullable = false)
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

    @Column(nullable = false)
    private long totalAmount;

    @Column(nullable = false, updatable = false)
    private long depositAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DepositStatus depositStatus = DepositStatus.NON_PERCUE;

    /** Conditions de retour figées à la réservation (RG-15 à RG-17) ; vides pour une réservation ancienne. */
    private Long dailyPrice;

    @Column(columnDefinition = "text")
    private String tariffSnapshot;

    private Integer kmIncludedPerDay;
    private Long extraKmPrice;
    private Long fuelEighthPrice;

    private Instant depositReceivedAt;

    private Instant depositSettledAt;

    /** Part de la caution retenue pour des frais ou des dégâts ; jamais plus que la caution (RG-17). */
    @Column(nullable = false)
    private long depositWithheld;

    @Column(nullable = false, updatable = false)
    private UUID commissionRateId;

    @Column(nullable = false, updatable = false)
    private int commissionRateBp;

    /** 9.3 : barème d'annulation en vigueur quand le client a réservé. */
    @Column(updatable = false)
    private Integer cancellationWindowHours;

    @Column(updatable = false)
    private Integer cancellationBeforePercent;

    @Column(updatable = false)
    private Integer cancellationAfterPercent;

    /** F-PRO-05 : confirmation automatique ou manuelle, telle qu'elle était quand le client a réservé. */
    @Column(updatable = false)
    private Boolean autoConfirm;

    @ElementCollection
    @CollectionTable(name = "reservation_options", joinColumns = @JoinColumn(name = "reservation_id"))
    @OrderColumn(name = "position")
    private List<ReservationOption> options = new ArrayList<>();

    /** Heure limite de paiement en ligne (8.6) ; vide pour une réservation sans paiement en attente ou déjà payée. */
    private Instant paymentExpiresAt;

    /** Part payée en ligne : le total en ligne, l'acompte (frais de service compris) en mode mixte, rien en direct. */
    @Column(nullable = false)
    private long onlineAmount;

    /** Heure limite de réponse de l'établissement en confirmation manuelle (RG-18). */
    private Instant confirmationDeadline;

    // Heures limites, chacune enregistrée quand son compte à rebours démarre : les réglages ne sont plus relus ensuite.

    /** 8.4 : à partir de cette heure, l'établissement peut déclarer le client non présenté. */
    private Instant noShowAt;

    /** 8.4 : jusqu'à cette heure, le client peut contester l'absence ; la part gardée reste bloquée. */
    private Instant noShowContestUntil;

    private Instant noShowContestedAt;

    private Instant noShowSettledAt;

    /** 9.6 : l'alerte « restée confirmée après la fin prévue » est déjà créée, une seule fois. */
    private Instant unfinishedAlertedAt;

    /** CONFIRMEE (part gardée libérée) ou ANNULEE (absence annulée par l'administrateur). */
    private String noShowDecision;

    /** 8.4, étape 5 : sans réponse du client à cette heure, l'encaissement direct est considéré comme confirmé. */
    private Instant clientConfirmationDeadline;

    /** 8.7 : à cette heure, une location toujours en cours est terminée et ses fonds libérés. */
    private Instant autoReleaseAt;

    /** 8.7 : première libération d'une longue location ; vide pour une location courte ou une fois faite. */
    private Instant firstReleaseAt;

    private Integer firstReleasePercent;

    /** 8.5 : heure à laquelle vérifier qu'une location terminée a bien été encaissée. */
    private Instant uncollectedAlertAt;

    /** « Véhicule remis » (8.7) et « Véhicule rendu ». */
    private Instant handedOverAt;

    /** MKT-05 : d'où vient la réservation. */
    private String utmSource;

    private String utmCampaign;

    /** MKT-10 : le client a accepté la publicité ; sans cela, aucun événement n'est envoyé à Meta. */
    private boolean adsConsent;

    private Instant purchaseTrackedAt;

    private Instant startRemindedAt;

    private Instant endRemindedAt;

    private Instant returnedAt;

    /** F-PRO-35 : la personne de l'établissement qui a créé la réservation au guichet. */
    private UUID counterBy;

    /** F-CLI-43 : jeton opaque du QR code, jamais l'identifiant de la réservation. */
    private String qrToken;

    private Instant cancelledAt;

    private String cancelReason;

    /** CLIENT ou PARKING (RG-20). */
    private String cancelledBy;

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
        this.paymentExpiresAt = draft.paymentExpiresAt();
        this.onlineAmount = draft.onlineAmount();
        this.confirmationDeadline = draft.confirmationDeadline();
        this.options = new ArrayList<>(draft.options());
        this.createdByCounter = draft.createdByCounter();
    }

    /** 9.3 : fige le barème d'annulation, avant le premier enregistrement. */
    public void freezeCancellation(CancellationScale scale) {
        this.cancellationWindowHours = scale.windowHours();
        this.cancellationBeforePercent = scale.beforePercent();
        this.cancellationAfterPercent = scale.afterPercent();
    }

    /** F-PRO-05 : fige le mode de confirmation, avant le premier enregistrement. */
    public void createdAtCounter(UUID staffId) {
        this.counterBy = staffId;
    }

    /** Donne le jeton du QR code, une seule fois. */
    public void issueQrToken(String token) {
        if (qrToken != null) {
            throw new IllegalStateException("Le QR code existe déjà");
        }
        this.qrToken = token;
    }

    public void freezeConfirmation(boolean autoConfirm) {
        this.autoConfirm = autoConfirm;
    }

    /** 8.4 : démarre le délai de non-présentation d'une réservation confirmée. Sans effet s'il court déjà. */
    public void startNoShowCountdown(Instant at) {
        if (status == ReservationStatus.CONFIRMEE && noShowAt == null) {
            this.noShowAt = at;
        }
    }

    /**
     * 8.7 : démarre les délais de libération des fonds, à la remise du véhicule.
     *
     * @param firstRelease {@code null} pour une location qui n'est pas « longue »
     */
    public void startReleaseCountdowns(Instant autoRelease, Instant firstRelease, int firstPercent) {
        require(ReservationStatus.EN_COURS, "en cours");
        this.autoReleaseAt = autoRelease;
        this.firstReleaseAt = firstRelease;
        this.firstReleasePercent = firstRelease == null ? null : firstPercent;
    }

    public void firstReleaseDone() {
        this.firstReleaseAt = null;
    }

    /** 8.4, étape 5 : démarre le délai de réponse du client, à la saisie de l'encaissement. */
    public void startClientConfirmationCountdown(Instant deadline) {
        this.clientConfirmationDeadline = deadline;
    }

    public void clientConfirmationClosed() {
        this.clientConfirmationDeadline = null;
    }

    /** 8.5 : démarre le délai de contrôle de l'encaissement, quand la location se termine. */
    public void startUncollectedCountdown(Instant at) {
        require(ReservationStatus.TERMINEE, "terminée");
        this.uncollectedAlertAt = at;
    }

    public void uncollectedChecked() {
        this.uncollectedAlertAt = null;
    }

    /** 9.6 : paiement confirmé ; la confirmation est automatique ou attend l'établissement. */
    public void markPaid(boolean autoConfirm, Instant confirmationDeadline) {
        require(ReservationStatus.EN_ATTENTE_PAIEMENT, "payée");
        waitForConfirmation(autoConfirm, confirmationDeadline);
        this.paymentExpiresAt = null;
    }

    private void waitForConfirmation(boolean autoConfirm, Instant deadline) {
        this.status = autoConfirm ? ReservationStatus.CONFIRMEE : ReservationStatus.EN_ATTENTE_CONFIRMATION;
        this.confirmationDeadline = autoConfirm ? null : deadline;
    }

    /** 9.6, F-PRO-31 : l'établissement accepte. */
    public void accept() {
        require(ReservationStatus.EN_ATTENTE_CONFIRMATION, "en attente de confirmation");
        this.status = ReservationStatus.CONFIRMEE;
        this.confirmationDeadline = null;
    }

    /** 9.6, F-PRO-31 : l'établissement refuse. */
    public void refuse() {
        require(ReservationStatus.EN_ATTENTE_CONFIRMATION, "en attente de confirmation");
        this.status = ReservationStatus.REFUSEE;
        this.confirmationDeadline = null;
    }

    /** RG-18 : sans réponse de l'établissement dans le délai. */
    public void expireUnanswered() {
        require(ReservationStatus.EN_ATTENTE_CONFIRMATION, "en attente de confirmation");
        this.status = ReservationStatus.EXPIREE;
    }

    /** 8.4 : le client ne s'est pas présenté dans le délai de tolérance. */
    public void markNoShow() {
        require(ReservationStatus.CONFIRMEE, "confirmée");
        this.status = ReservationStatus.NON_PRESENTE;
    }

    /** 8.4 : après l'absence, démarre le délai pendant lequel le client peut la contester. */
    public void startNoShowContest(Instant until) {
        require(ReservationStatus.NON_PRESENTE, "non présentée");
        this.noShowContestUntil = until;
    }

    /** 8.4 : le client conteste son absence, dans le délai ; les fonds restent bloqués jusqu'à la décision. */
    public void contestNoShow(Instant when) {
        require(ReservationStatus.NON_PRESENTE, "non présentée");
        if (noShowContestUntil == null || noShowSettledAt != null || noShowContestedAt != null) {
            throw new IllegalStateException("Aucune absence à contester");
        }
        if (when.isAfter(noShowContestUntil)) {
            throw new IllegalStateException("Le délai de contestation est passé");
        }
        this.noShowContestedAt = when;
    }

    /** 8.4 : l'absence est réglée, sans contestation (délai passé) ou par décision de l'administrateur. */
    public void settleNoShow(String decision, Instant when) {
        require(ReservationStatus.NON_PRESENTE, "non présentée");
        if (noShowSettledAt != null) {
            throw new IllegalStateException("Absence déjà réglée");
        }
        this.noShowDecision = decision;
        this.noShowSettledAt = when;
    }

    public void attribution(String source, String campaign, boolean adsConsent) {
        this.utmSource = clip(source);
        this.utmCampaign = clip(campaign);
        this.adsConsent = adsConsent;
    }

    private static String clip(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String text = value.strip();
        return text.length() > 100 ? text.substring(0, 100) : text;
    }

    public void purchaseTracked(Instant when) {
        this.purchaseTrackedAt = when;
    }

    /**
     * F-CLI-27 : la nouvelle fin bloque le calendrier pendant que le client paie son supplément en ligne. La base, le
     * total et la durée ne changent qu'avec {@link #applyExtension}.
     */
    public void holdExtensionEnd(Instant newEnd) {
        requireInProgress(newEnd);
        this.endAt = newEnd;
    }

    /** F-CLI-27 : le supplément n'a pas été payé à temps, l'ancienne date de fin revient. */
    public void restoreEnd(Instant previousEnd) {
        this.endAt = previousEnd;
    }

    /**
     * F-CLI-27 : la prolongation entre en vigueur. Le supplément s'ajoute à la base de commission ; payé en ligne, il
     * s'ajoute aussi à la part payée en ligne. Les rappels de fin repartent de la nouvelle date.
     */
    public void applyExtension(Instant newEnd, int newDays, long supplement, boolean online) {
        requireInProgress(newEnd);
        this.endAt = newEnd;
        this.days = newDays;
        this.baseAmount += supplement;
        this.totalAmount += supplement;
        if (online) {
            this.onlineAmount += supplement;
        }
        this.endRemindedAt = null;
        this.unfinishedAlertedAt = null;
    }

    private void requireInProgress(Instant newEnd) {
        if (status != ReservationStatus.EN_COURS) {
            throw new IllegalStateException("Transition refusée : " + status + " n'est pas en cours");
        }
        if (!newEnd.isAfter(startAt)) {
            throw new IllegalStateException("La nouvelle fin précède le début");
        }
    }

    /** F-CLI-27 : la libération automatique des fonds suit la nouvelle fin (seulement si elle est déjà programmée). */
    public void rescheduleAutoRelease(Instant at) {
        if (this.autoReleaseAt != null) {
            this.autoReleaseAt = at;
        }
    }

    public void startReminded(Instant when) {
        this.startRemindedAt = when;
    }

    public void endReminded(Instant when) {
        this.endRemindedAt = when;
    }

    /** F-PRO-32 : la remise du véhicule commence la location. */
    public void handOver(Instant when) {
        require(ReservationStatus.CONFIRMEE, "confirmée");
        this.status = ReservationStatus.EN_COURS;
        this.handedOverAt = when;
    }

    /** Fige les conditions de retour que le client a vues en réservant. */
    public void freezeReturnTerms(long dailyPrice, Integer kmIncludedPerDay, Long extraKmPrice, Long fuelEighthPrice) {
        this.dailyPrice = dailyPrice;
        this.kmIncludedPerDay = kmIncludedPerDay;
        this.extraKmPrice = extraKmPrice;
        this.fuelEighthPrice = fuelEighthPrice;
    }

    /** Tarif vu par le client en réservant (prix, forfaits, chauffeur, saisons), en JSON. */
    public void freezeTariff(String snapshot) {
        this.tariffSnapshot = snapshot;
    }

    /** F-PRO-32 : la caution est encaissée par l'établissement, avant ou pendant la location (8.2). */
    public void receiveDeposit(Instant when) {
        if (depositAmount <= 0) {
            throw new IllegalStateException("Aucune caution sur cette réservation");
        }
        if (status != ReservationStatus.CONFIRMEE && status != ReservationStatus.EN_COURS) {
            throw new IllegalStateException("Caution : réservation " + status);
        }
        if (depositStatus != DepositStatus.NON_PERCUE) {
            throw new IllegalStateException("Caution déjà encaissée");
        }
        this.depositStatus = DepositStatus.PERCUE;
        this.depositReceivedAt = when;
    }

    /**
     * F-PRO-33 : restitution de la caution à la fin de la location, entière ou diminuée de ce qui est retenu.
     * La retenue ne dépasse jamais la caution.
     */
    public void settleDeposit(long withheld, Instant when) {
        if (depositStatus != DepositStatus.PERCUE) {
            throw new IllegalStateException("Caution non encaissée ou déjà réglée");
        }
        if (status != ReservationStatus.EN_COURS
                && status != ReservationStatus.TERMINEE
                && status != ReservationStatus.EN_LITIGE) {
            throw new IllegalStateException("Caution : réservation " + status);
        }
        if (withheld < 0 || withheld > depositAmount) {
            throw new IllegalArgumentException("La retenue dépasse la caution");
        }
        this.depositWithheld = withheld;
        this.depositStatus = withheld == 0 ? DepositStatus.RENDUE : DepositStatus.RETENUE_PARTIELLE;
        this.depositSettledAt = when;
    }

    /** F-CLI-54 : un litige s'ouvre pendant la location ou après le retour ; les fonds restent bloqués. */
    public void openDispute() {
        if (status != ReservationStatus.EN_COURS && status != ReservationStatus.TERMINEE) {
            throw new IllegalStateException("Transition refusée : " + status + " ne peut pas être contestée");
        }
        this.status = ReservationStatus.EN_LITIGE;
    }

    /** F-ADM-40 : la décision de l'administrateur termine la location (9.6). */
    public void closeDispute() {
        require(ReservationStatus.EN_LITIGE, "en litige");
        this.status = ReservationStatus.TERMINEE;
    }

    /**
     * F-CLI-54 : le véhicule est rendu alors qu'un litige est ouvert. Le retour est enregistré, la location reste en
     * litige : les fonds ne partent qu'à la décision.
     */
    public void returnDuringDispute(Instant when) {
        require(ReservationStatus.EN_LITIGE, "en litige");
        if (handedOverAt == null || returnedAt != null) {
            throw new IllegalStateException("Le véhicule n'est pas remis, ou déjà rendu");
        }
        this.returnedAt = when;
    }

    /** « Véhicule rendu », ou terminée d'office quand le délai de libération des fonds est passé. */
    public void complete(Instant when, boolean automatic) {
        require(ReservationStatus.EN_COURS, "en cours");
        this.status = ReservationStatus.TERMINEE;
        if (!automatic) {
            this.returnedAt = when;
        }
    }

    /** 9.6, décision du 23/12/2026 : l'administrateur juge qu'une location restée confirmée après sa fin a eu lieu. */
    public void completeByAdmin(Instant when) {
        require(ReservationStatus.CONFIRMEE, "confirmée");
        this.status = ReservationStatus.TERMINEE;
        this.returnedAt = when;
    }

    /** 9.6 : l'alerte de location restée confirmée est créée. */
    public boolean isUnfinishedAlerted() {
        return unfinishedAlertedAt != null;
    }

    public void unfinishedAlerted(Instant when) {
        this.unfinishedAlertedAt = when;
    }

    /** 9.3 : annulation par le client, tant que la location n'a pas commencé. */
    public void cancelByClient(String reason, Instant when) {
        if (status != ReservationStatus.EN_ATTENTE_PAIEMENT
                && status != ReservationStatus.EN_ATTENTE_CONFIRMATION
                && status != ReservationStatus.CONFIRMEE) {
            throw new IllegalStateException("Transition refusée : " + status + " ne peut pas être annulée");
        }
        cancel(ReservationStatus.ANNULEE_CLIENT, "CLIENT", reason, when);
    }

    /** RG-20 : annulation par l'établissement d'une réservation confirmée. */
    public void cancelByParking(String reason, Instant when) {
        require(ReservationStatus.CONFIRMEE, "confirmée");
        cancel(ReservationStatus.ANNULEE_PARKING, "PARKING", reason, when);
    }

    private void cancel(ReservationStatus target, String by, String reason, Instant when) {
        this.status = target;
        this.cancelledBy = by;
        this.cancelReason = reason;
        this.cancelledAt = when;
        this.paymentExpiresAt = null;
        this.confirmationDeadline = null;
    }

    /** Base de la commission : le total sans les frais de service (8.1). */
    public long commissionBase() {
        return totalAmount - serviceFee;
    }

    /** Part de l'acompte qui compte dans la base de commission (mode mixte). */
    public long depositPart() {
        return onlineAmount > 0 && paymentMode == PaymentMode.MIXTE ? onlineAmount - serviceFee : 0;
    }

    /** 9.6 : délai de paiement dépassé, ou paiement échoué. */
    public void expire() {
        require(ReservationStatus.EN_ATTENTE_PAIEMENT, "expirée");
        this.status = ReservationStatus.EXPIREE;
    }

    /**
     * Paiement arrivé après l'expiration et véhicule encore libre : la réservation reprend là où elle en était.
     * Réservé à une réservation expirée faute de paiement (heure limite conservée).
     */
    public void reinstate(boolean autoConfirm, Instant confirmationDeadline) {
        require(ReservationStatus.EXPIREE, "rétablie");
        if (paymentExpiresAt == null) {
            throw new IllegalStateException("Transition refusée : cette réservation n'a pas expiré faute de paiement");
        }
        waitForConfirmation(autoConfirm, confirmationDeadline);
        this.paymentExpiresAt = null;
    }

    private void require(ReservationStatus expected, String action) {
        if (status != expected) {
            throw new IllegalStateException("Transition refusée : " + status + " n'est pas " + action);
        }
    }

    /** Fin de la période bloquée : la fin prévue plus la marge de préparation. */
    public Instant blockedUntil() {
        return endAt.plusSeconds(preparationMarginMinutes * 60L);
    }
}
