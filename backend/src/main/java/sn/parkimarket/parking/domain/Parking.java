package sn.parkimarket.parking.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Établissement : parking, concession, agence de location ou vendeur (cahier des charges 10.1). */
@Entity
@Table(name = "parkings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Parking extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID ownerId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EstablishmentType type;

    @Column(nullable = false)
    private String country = "SN";

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, updatable = false)
    private String slug;

    private String description;

    @Column(nullable = false)
    private String ninea;

    @Column(nullable = false)
    private String rccm;

    @Column(nullable = false)
    private String phone;

    @Column(nullable = false)
    private String address;

    @Column(nullable = false)
    private UUID cityId;

    private UUID districtId;
    private BigDecimal latitude;
    private BigDecimal longitude;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ParkingStatus status;

    @Column(nullable = false)
    private boolean verified;

    private Instant deletedAt;

    /** Motif du refus ou de la suspension, montré au propriétaire. */
    private String statusReason;

    @Column(nullable = false)
    private Instant submittedAt;

    private Instant reviewedAt;
    private UUID reviewedBy;

    /** Dernier dépôt ou retrait d'une pièce : il périme la fiche qu'un administrateur a sous les yeux. */
    private Instant dossierChangedAt;

    /** F-PRO-01 : toute demande attend la validation de l'administrateur. */
    @Builder
    private Parking(
            UUID ownerId,
            EstablishmentType type,
            String name,
            String slug,
            String description,
            String ninea,
            String rccm,
            String phone,
            String address,
            UUID cityId,
            UUID districtId,
            BigDecimal latitude,
            BigDecimal longitude,
            Instant submittedAt) {
        this.submittedAt = submittedAt;
        this.ownerId = ownerId;
        this.type = type;
        this.name = name;
        this.slug = slug;
        this.description = description;
        this.ninea = ninea;
        this.rccm = rccm;
        this.phone = phone;
        this.address = address;
        this.cityId = cityId;
        this.districtId = districtId;
        this.latitude = latitude;
        this.longitude = longitude;
        this.status = ParkingStatus.EN_ATTENTE_VALIDATION;
    }

    /** Le dossier déjà validé ne se modifie plus sans l'administrateur. */
    public boolean acceptsDocuments() {
        return status == ParkingStatus.EN_ATTENTE_VALIDATION || status == ParkingStatus.REFUSE;
    }

    public boolean acceptsPhotos() {
        return status != ParkingStatus.SUSPENDU;
    }

    public void dossierChanged(Instant when) {
        this.dossierChangedAt = when;
    }

    /** Les transitions sont celles de la section 9.6 ; toute autre est refusée. */
    public void approve(UUID admin, Instant when) {
        review(ParkingStatus.EN_ATTENTE_VALIDATION, ParkingStatus.VALIDE, null, admin, when);
    }

    public void reject(String reason, UUID admin, Instant when) {
        review(ParkingStatus.EN_ATTENTE_VALIDATION, ParkingStatus.REFUSE, reason, admin, when);
    }

    public void suspend(String reason, UUID admin, Instant when) {
        review(ParkingStatus.VALIDE, ParkingStatus.SUSPENDU, reason, admin, when);
    }

    public void reactivate(UUID admin, Instant when) {
        review(ParkingStatus.SUSPENDU, ParkingStatus.VALIDE, null, admin, when);
    }

    public void resubmit(Instant when) {
        require(ParkingStatus.REFUSE);
        this.status = ParkingStatus.EN_ATTENTE_VALIDATION;
        this.statusReason = null;
        this.submittedAt = when;
    }

    /** Correction d'un dossier refusé ; l'adresse de la page (slug) ne change pas. */
    public void correct(Details details) {
        require(ParkingStatus.REFUSE);
        this.type = details.type();
        this.name = details.name();
        this.description = details.description();
        this.ninea = details.ninea();
        this.rccm = details.rccm();
        this.phone = details.phone();
        this.address = details.address();
        this.cityId = details.cityId();
        this.districtId = details.districtId();
        this.latitude = details.latitude();
        this.longitude = details.longitude();
    }

    /** F-ADM-11 : le badge ne s'accorde qu'à un établissement validé ; il se retire à tout moment. */
    public void verify() {
        require(ParkingStatus.VALIDE);
        if (verified) {
            throw new IllegalStateException("Badge déjà attribué");
        }
        this.verified = true;
    }

    public void unverify() {
        if (!verified) {
            throw new IllegalStateException("Aucun badge à retirer");
        }
        this.verified = false;
    }

    public record Details(
            EstablishmentType type,
            String name,
            String description,
            String ninea,
            String rccm,
            String phone,
            String address,
            UUID cityId,
            UUID districtId,
            BigDecimal latitude,
            BigDecimal longitude) {}

    private void review(ParkingStatus from, ParkingStatus to, String reason, UUID admin, Instant when) {
        require(from);
        this.status = to;
        this.statusReason = reason;
        this.reviewedBy = admin;
        this.reviewedAt = when;
    }

    private void require(ParkingStatus expected) {
        if (status != expected) {
            throw new IllegalStateException("Transition refusée depuis " + status);
        }
    }
}
