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
            BigDecimal longitude) {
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
}
