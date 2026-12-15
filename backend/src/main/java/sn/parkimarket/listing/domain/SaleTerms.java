package sn.parkimarket.listing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Prix et conditions d'une vente (F-PRO-21). */
@Entity
@Table(name = "sale_terms")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class SaleTerms {

    @Id
    private UUID listingId;

    private long price;
    private boolean negotiable;

    @Enumerated(EnumType.STRING)
    @Column(name = "condition")
    private VehicleCondition condition;

    private Integer warrantyMonths;
    private String maintenanceHistory;
    private Long depositAmount;
}
