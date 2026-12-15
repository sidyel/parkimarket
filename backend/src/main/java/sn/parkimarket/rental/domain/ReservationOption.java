package sn.parkimarket.rental.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Option payante retenue sur une réservation, avec son prix figé. */
@Embeddable
public record ReservationOption(
        @Column(name = "name") String name,
        @Column(name = "price") long price,
        @Column(name = "amount") long amount) {}
