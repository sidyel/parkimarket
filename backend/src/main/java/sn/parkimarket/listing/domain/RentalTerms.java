package sn.parkimarket.listing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** Prix et durées d'une location (F-PRO-20), en FCFA entiers (RG-01). */
@Entity
@Table(name = "rental_terms")
@Getter
@NoArgsConstructor
@AllArgsConstructor
public class RentalTerms {

    @Id
    private UUID listingId;

    private long pricePerDay;
    private Long pricePerWeek;
    private Long pricePerMonth;
    private Long chauffeurPricePerDay;
    private Long deposit;
    private int minDays;
    private int maxDays;
}
