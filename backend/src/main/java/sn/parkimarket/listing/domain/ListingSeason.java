package sn.parkimarket.listing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import java.time.LocalDate;

/** Période de tarif saisonnier d'une annonce de location (F-PRO-23) : dates de Dakar, bornes comprises. */
@Embeddable
public record ListingSeason(
        @Column(name = "name") String name,
        @Column(name = "starts_on") LocalDate startsOn,
        @Column(name = "ends_on") LocalDate endsOn,
        @Column(name = "price_per_day") long pricePerDay) {

    public boolean covers(LocalDate day) {
        return !day.isBefore(startsOn) && !day.isAfter(endsOn);
    }
}
