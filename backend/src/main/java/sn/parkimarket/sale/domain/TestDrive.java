package sn.parkimarket.sale.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** F-CLI-31 : demande d'essai. Toute transition passe par ces méthodes. */
@Entity
@Table(name = "test_drive_requests")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TestDrive extends BaseEntity {

    public static final String NOT_OPEN = "TEST_DRIVE_NOT_OPEN";
    public static final String PAST_DATE = "TEST_DRIVE_PAST_DATE";

    @Column(nullable = false, updatable = false)
    private UUID clientId;

    @Column(nullable = false, updatable = false)
    private UUID listingId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false)
    private Instant proposedAt;

    private Instant counterAt;

    private Instant confirmedAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TestDriveStatus status = TestDriveStatus.DEMANDEE;

    public TestDrive(UUID clientId, UUID listingId, UUID parkingId, Instant proposedAt, Instant now) {
        requireFuture(proposedAt, now);
        this.clientId = clientId;
        this.listingId = listingId;
        this.parkingId = parkingId;
        this.proposedAt = proposedAt;
    }

    /** L'établissement accepte la date demandée. */
    public void confirm(Instant now) {
        require(TestDriveStatus.DEMANDEE);
        confirmedAt = proposedAt;
        status = TestDriveStatus.CONFIRMEE;
    }

    /** L'établissement propose une autre date. */
    public void propose(Instant other, Instant now) {
        require(TestDriveStatus.DEMANDEE);
        requireFuture(other, now);
        counterAt = other;
        status = TestDriveStatus.AUTRE_DATE;
    }

    /** Le client accepte l'autre date. */
    public void acceptCounter() {
        require(TestDriveStatus.AUTRE_DATE);
        confirmedAt = counterAt;
        status = TestDriveStatus.CONFIRMEE;
    }

    /** Refus de l'établissement (demande) ou du client (autre date). */
    public void refuse() {
        if (!status.open()) {
            throw new SaleException(NOT_OPEN, "Cette demande n'est plus ouverte.");
        }
        status = TestDriveStatus.REFUSEE;
    }

    public void cancel() {
        if (!status.open() && status != TestDriveStatus.CONFIRMEE) {
            throw new SaleException(NOT_OPEN, "Cette demande n'est plus ouverte.");
        }
        status = TestDriveStatus.ANNULEE;
    }

    private void require(TestDriveStatus expected) {
        if (status != expected) {
            throw new SaleException(NOT_OPEN, "Cette demande n'attend pas cette réponse.");
        }
    }

    private static void requireFuture(Instant at, Instant now) {
        if (!at.isAfter(now)) {
            throw new SaleException(PAST_DATE, "Choisissez une date à venir.");
        }
    }
}
