package sn.parkimarket.listing.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

/** Option payante d'une annonce de location (F-PRO-20). */
@Embeddable
public record ListingOption(
        @Column(name = "name") String name,
        @Column(name = "price") long price,

        @Enumerated(EnumType.STRING) @Column(name = "pricing_unit")
        PricingUnit pricingUnit) {}
