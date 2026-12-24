package sn.parkimarket.listing.domain;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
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
 * Annonce de location ou de vente. Toute transition de statut passe par ces méthodes (9.6) ; « sans badge »,
 * le texte et les photos d'une annonce publiée attendent la décision de l'administrateur (F-PRO-24).
 */
@Entity
@Table(name = "listings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Listing extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID vehicleId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private ListingType type;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ListingStatus status = ListingStatus.BROUILLON;

    @Column(nullable = false)
    private String title;

    @Column(nullable = false)
    private boolean titleCustom;

    private String description;

    @Column(nullable = false, updatable = false)
    private String shortCode;

    private String statusReason;

    @Column(nullable = false)
    private boolean suspendedByAdmin;

    /** F-PRO-22 : suspendue parce que le véhicule est bloqué pour un achat. */
    private boolean suspendedForPurchase;

    /** F-PRO-13 : suspendue parce que l'assurance du véhicule est expirée. */
    private boolean suspendedForInsurance;

    private Instant submittedAt;
    private Instant publishedAt;
    private Instant reviewedAt;
    private UUID reviewedBy;

    @Column(nullable = false)
    private boolean pendingText;

    private String pendingTitle;
    private String pendingDescription;

    @Column(nullable = false)
    private boolean pendingPhotos;

    private String changeReason;
    private Instant deletedAt;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "listing_options", joinColumns = @JoinColumn(name = "listing_id"))
    @OrderColumn(name = "position")
    private List<ListingOption> options = new ArrayList<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "listing_seasons", joinColumns = @JoinColumn(name = "listing_id"))
    @OrderColumn(name = "position")
    private List<ListingSeason> seasons = new ArrayList<>();

    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(name = "listing_photos", joinColumns = @JoinColumn(name = "listing_id"))
    @OrderColumn(name = "position")
    @Column(name = "photo_id", nullable = false)
    private List<UUID> livePhotoIds = new ArrayList<>();

    public Listing(UUID vehicleId, UUID parkingId, ListingType type, String generatedTitle, String shortCode) {
        this.vehicleId = vehicleId;
        this.parkingId = parkingId;
        this.type = type;
        this.title = generatedTitle;
        this.shortCode = shortCode;
    }

    /** Publication immédiate pour un établissement avec badge, sinon modération (F-PRO-24). */
    public void submit(boolean trusted, Instant now) {
        boolean resumable = status == ListingStatus.SUSPENDUE && !suspendedByAdmin && !suspendedForInsurance;
        require(status == ListingStatus.BROUILLON || status == ListingStatus.REFUSEE || resumable);
        this.submittedAt = now;
        this.statusReason = null;
        if (trusted) {
            publish(now);
        } else {
            this.status = ListingStatus.EN_MODERATION;
        }
    }

    public void approve(UUID admin, Instant now) {
        require(status == ListingStatus.EN_MODERATION);
        publish(now);
        reviewed(admin, now);
    }

    public void reject(String reason, UUID admin, Instant now) {
        require(status == ListingStatus.EN_MODERATION);
        this.status = ListingStatus.REFUSEE;
        this.statusReason = reason;
        reviewed(admin, now);
    }

    /** « Demander une correction » (F-ADM-20) : retour en brouillon avec le motif. */
    public void requestCorrection(String reason, UUID admin, Instant now) {
        require(status == ListingStatus.EN_MODERATION);
        this.status = ListingStatus.BROUILLON;
        this.statusReason = reason;
        reviewed(admin, now);
    }

    /** Une modification en attente devient le contenu courant : la remise en ligne repassera en modération. */
    public void suspendByOwner() {
        require(status == ListingStatus.PUBLIEE);
        this.status = ListingStatus.SUSPENDUE;
        this.suspendedByAdmin = false;
        applyPendingText();
        this.pendingPhotos = false;
        this.changeReason = null;
    }

    public void suspendForPurchase() {
        require(status == ListingStatus.PUBLIEE);
        this.status = ListingStatus.SUSPENDUE;
        this.suspendedForPurchase = true;
    }

    /** F-PRO-13 : une annonce de location est suspendue tant que l'assurance du véhicule est expirée. */
    public void suspendForInsurance() {
        require(status == ListingStatus.PUBLIEE);
        this.status = ListingStatus.SUSPENDUE;
        this.suspendedForInsurance = true;
    }

    /** Une assurance valable est déposée : l'annonce revient en ligne. */
    public void resumeAfterInsurance() {
        require(status == ListingStatus.SUSPENDUE && suspendedForInsurance);
        this.status = ListingStatus.PUBLIEE;
        this.suspendedForInsurance = false;
    }

    /** Le blocage d'achat est terminé sans vente : l'annonce de location revient en ligne. */
    public void resumeAfterPurchase() {
        require(status == ListingStatus.SUSPENDUE && suspendedForPurchase);
        this.status = ListingStatus.PUBLIEE;
        this.suspendedForPurchase = false;
    }

    public void suspendByAdmin(String reason, UUID admin, Instant now) {
        require(status == ListingStatus.PUBLIEE || status == ListingStatus.SUSPENDUE);
        this.status = ListingStatus.SUSPENDUE;
        this.suspendedByAdmin = true;
        this.statusReason = reason;
        reviewed(admin, now);
    }

    public void reactivate(UUID admin, Instant now) {
        require(status == ListingStatus.SUSPENDUE && suspendedByAdmin);
        this.status = ListingStatus.PUBLIEE;
        this.suspendedByAdmin = false;
        this.statusReason = null;
        reviewed(admin, now);
    }

    public void archive() {
        require(status != ListingStatus.ARCHIVEE);
        this.status = ListingStatus.ARCHIVEE;
        clearPending();
    }

    /** Une annonce refusée redevient un brouillon dès qu'on la corrige. */
    public void edited() {
        require(status != ListingStatus.ARCHIVEE);
        if (status == ListingStatus.REFUSEE) {
            this.status = ListingStatus.BROUILLON;
        }
    }

    /** @param title titre affiché : saisi, ou généré si {@code custom} est faux */
    public void describe(String title, boolean custom, String description) {
        this.title = title;
        this.titleCustom = custom;
        this.description = description;
    }

    /** @param customTitle {@code null} pour revenir au titre généré */
    public void proposeText(String customTitle, String description) {
        require(status == ListingStatus.PUBLIEE);
        this.pendingText = true;
        this.pendingTitle = customTitle;
        this.pendingDescription = description;
        this.changeReason = null;
    }

    public void withdrawPendingText() {
        this.pendingText = false;
        this.pendingTitle = null;
        this.pendingDescription = null;
    }

    public void proposePhotos(boolean differ) {
        require(status == ListingStatus.PUBLIEE);
        this.pendingPhotos = differ;
        if (differ) {
            this.changeReason = null;
        }
    }

    public boolean hasPendingChange() {
        return pendingText || pendingPhotos;
    }

    public void approveText(String generatedTitle) {
        require(pendingText);
        boolean custom = pendingTitle != null;
        describe(custom ? pendingTitle : generatedTitle, custom, pendingDescription);
        withdrawPendingText();
    }

    public void rejectChange(String reason) {
        require(hasPendingChange());
        clearPending();
        this.changeReason = reason;
    }

    public void publishPhotos(List<UUID> photoIds) {
        this.livePhotoIds.clear();
        this.livePhotoIds.addAll(photoIds);
        this.pendingPhotos = false;
    }

    /** Photos changées pendant la modération : la version lue par l'administrateur n'est plus la bonne. */
    public void resubmitted(Instant now) {
        this.submittedAt = now;
    }

    public void retitle(String generatedTitle) {
        if (!titleCustom) {
            this.title = generatedTitle;
        }
    }

    public void changeSeasons(List<ListingSeason> next) {
        this.seasons.clear();
        this.seasons.addAll(next);
    }

    public void changeOptions(List<ListingOption> next) {
        this.options.clear();
        this.options.addAll(next);
    }

    private void applyPendingText() {
        if (pendingText) {
            this.titleCustom = pendingTitle != null;
            if (pendingTitle != null) {
                this.title = pendingTitle;
            }
            this.description = pendingDescription;
        }
        withdrawPendingText();
    }

    private void clearPending() {
        withdrawPendingText();
        this.pendingPhotos = false;
    }

    private void publish(Instant now) {
        this.status = ListingStatus.PUBLIEE;
        if (publishedAt == null) {
            this.publishedAt = now;
        }
    }

    private void reviewed(UUID admin, Instant now) {
        this.reviewedBy = admin;
        this.reviewedAt = now;
    }

    private void require(boolean allowed) {
        if (!allowed) {
            throw new IllegalStateException("Transition refusée depuis " + status);
        }
    }
}
