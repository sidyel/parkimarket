package sn.parkimarket.listing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Conditions de location d'un établissement, toutes facultatives à la saisie (F-CLI-14, RG-14). */
@Entity
@Table(name = "rental_policies")
@EntityListeners(AuditingEntityListener.class)
@Getter
@NoArgsConstructor
public class RentalPolicy {

    @Id
    private UUID parkingId;

    private Long defaultDeposit;
    private int minDriverAge;
    private int minLicenseYears;
    private Integer kmIncludedPerDay;
    private Long extraKmPrice;

    /** F-PRO-05, RG-17 : prix du huitième de réservoir manquant ; vide, aucun frais de carburant. */
    private Long fuelPricePerEighth;

    /** Valeurs facultatives : absentes, ce sont les réglages de la plateforme qui s'appliquent (F-PRO-05). */
    private Integer preparationMarginMinutes;

    @Enumerated(EnumType.STRING)
    private CancellationPolicy cancellationPolicy;

    private Boolean autoConfirm;

    /** F-PRO-05, 8.1 : acompte sécurisé exigé pour un paiement direct, de 0 à 50 % ; vide : aucun. */
    private Integer directDepositPercent;

    @CreatedDate
    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    public RentalPolicy(UUID parkingId) {
        this.parkingId = parkingId;
    }

    public void changeFuelPrice(Long pricePerEighth) {
        this.fuelPricePerEighth = pricePerEighth;
    }

    public void requireDirectDeposit(Integer percent) {
        this.directDepositPercent = percent;
    }

    public void changeBooking(Integer marginMinutes, CancellationPolicy cancellation, Boolean autoConfirm) {
        this.preparationMarginMinutes = marginMinutes;
        this.cancellationPolicy = cancellation;
        this.autoConfirm = autoConfirm;
    }

    public void change(Long deposit, int driverAge, int licenseYears, Integer kmPerDay, Long kmPrice) {
        this.defaultDeposit = deposit;
        this.minDriverAge = driverAge;
        this.minLicenseYears = licenseYears;
        this.kmIncludedPerDay = kmPerDay;
        this.extraKmPrice = kmPrice;
    }
}
