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

/** F-CLI-32 : offre de prix, contre-offre, acceptation. Montants en FCFA entiers. */
@Entity
@Table(name = "price_offers")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PriceOffer extends BaseEntity {

    public static final String NOT_OPEN = "OFFER_NOT_OPEN";
    public static final String BAD_AMOUNT = "OFFER_BAD_AMOUNT";

    @Column(nullable = false, updatable = false)
    private UUID clientId;

    @Column(nullable = false, updatable = false)
    private UUID listingId;

    @Column(nullable = false, updatable = false)
    private UUID parkingId;

    @Column(nullable = false, updatable = false)
    private long amount;

    private Long counterAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private OfferStatus status = OfferStatus.EN_ATTENTE;

    @Column(nullable = false)
    private Instant expiresAt;

    private Long agreedAmount;

    public PriceOffer(UUID clientId, UUID listingId, UUID parkingId, long amount, long listedPrice, Instant expiresAt) {
        if (amount <= 0 || amount >= listedPrice) {
            throw new SaleException(BAD_AMOUNT, "Proposez un prix inférieur au prix affiché.");
        }
        this.clientId = clientId;
        this.listingId = listingId;
        this.parkingId = parkingId;
        this.amount = amount;
        this.expiresAt = expiresAt;
    }

    /** L'établissement accepte le prix proposé ; il reste valable jusqu'à {@code validUntil}. */
    public void accept(Instant validUntil) {
        require(OfferStatus.EN_ATTENTE);
        agree(amount, validUntil);
    }

    /** Le client accepte la contre-offre. */
    public void acceptCounter(Instant validUntil) {
        require(OfferStatus.CONTRE_OFFRE);
        agree(counterAmount, validUntil);
    }

    public void counter(long newAmount, long listedPrice, Instant expiresAt) {
        require(OfferStatus.EN_ATTENTE);
        if (newAmount <= amount || newAmount > listedPrice) {
            throw new SaleException(BAD_AMOUNT, "La contre-offre doit être entre l'offre et le prix affiché.");
        }
        counterAmount = newAmount;
        this.expiresAt = expiresAt;
        status = OfferStatus.CONTRE_OFFRE;
    }

    /** Refus de l'établissement (offre) ou du client (contre-offre). */
    public void refuse() {
        requireOpen();
        status = OfferStatus.REFUSEE;
    }

    public void cancel() {
        requireOpen();
        status = OfferStatus.ANNULEE;
    }

    public void expire() {
        requireOpen();
        status = OfferStatus.EXPIREE;
    }

    /** Un prix négocié vaut tant que l'offre acceptée n'a pas expiré. */
    public boolean priceValid(Instant now) {
        return status == OfferStatus.ACCEPTEE && expiresAt.isAfter(now);
    }

    private void agree(long price, Instant validUntil) {
        agreedAmount = price;
        expiresAt = validUntil;
        status = OfferStatus.ACCEPTEE;
    }

    private void require(OfferStatus expected) {
        if (status != expected) {
            throw new SaleException(NOT_OPEN, "Cette offre n'attend pas cette réponse.");
        }
    }

    private void requireOpen() {
        if (!status.open()) {
            throw new SaleException(NOT_OPEN, "Cette offre n'est plus ouverte.");
        }
    }
}
