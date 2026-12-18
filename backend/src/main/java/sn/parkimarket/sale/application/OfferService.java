package sn.parkimarket.sale.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.sale.domain.OfferStatus;
import sn.parkimarket.sale.domain.PriceOffer;
import sn.parkimarket.sale.domain.SaleException;
import sn.parkimarket.sale.infrastructure.PriceOfferRepository;

/**
 * F-CLI-32, F-PRO-40 : offre de prix si l'annonce est négociable, contre-offre, acceptation. Une seule offre active par
 * client et par annonce (garanti aussi en base). Un prix accepté reste valable pour un blocage d'achat (RG-30).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class OfferService {

    public static final String NOT_NEGOTIABLE = "OFFER_NOT_NEGOTIABLE";
    public static final String ALREADY_ACTIVE = "OFFER_ALREADY_ACTIVE";

    private final PriceOfferRepository offers;
    private final PublicListingService listings;
    private final ParkingAccess parkings;
    private final SaleNotices notices;
    private final SettingService settings;
    private final Clock clock;

    public record View(
            UUID id,
            UUID listingId,
            String listingTitle,
            String clientName,
            long listedPrice,
            long amount,
            Long counterAmount,
            Long agreedAmount,
            Instant expiresAt,
            OfferStatus status) {}

    // ----- client -----

    public View offer(UUID clientId, UUID listingId, long amount) {
        var sale = listings.saleOf(listingId);
        if (!sale.negotiable()) {
            throw new ApiException(
                    HttpStatus.CONFLICT, NOT_NEGOTIABLE, "Le prix de cette annonce n'est pas négociable.");
        }
        if (parkings.staffOf(sale.parkingId()).contains(clientId)) {
            throw new ApiException(HttpStatus.CONFLICT, "SALE_OWN_ESTABLISHMENT", "C'est votre propre annonce.");
        }
        if (offers.findFirstByClientIdAndListingIdAndStatusOrderByExpiresAtDesc(
                                clientId, listingId, OfferStatus.EN_ATTENTE)
                        .isPresent()
                || offers.findFirstByClientIdAndListingIdAndStatusOrderByExpiresAtDesc(
                                clientId, listingId, OfferStatus.CONTRE_OFFRE)
                        .isPresent()) {
            throw new ApiException(
                    HttpStatus.CONFLICT, ALREADY_ACTIVE, "Vous avez déjà une offre en cours pour ce véhicule.");
        }
        PriceOffer offer = offers.saveAndFlush(guard(
                () -> new PriceOffer(clientId, listingId, sale.parkingId(), amount, sale.price(), responseDeadline())));
        notices.toStaff(
                sale.parkingId(),
                "OFFER_RECEIVED",
                "sale.offer.received",
                notices.name(clientId),
                SaleNotices.amount(amount),
                sale.title());
        return view(offer, sale.title(), sale.price(), null);
    }

    @Transactional(readOnly = true)
    public List<View> mine(UUID clientId) {
        return views(offers.findTop100ByClientIdOrderByCreatedAtDesc(clientId), false);
    }

    public View acceptCounter(UUID clientId, UUID id) {
        PriceOffer offer = ofClient(clientId, id);
        guard(() -> {
            offer.acceptCounter(validity());
            return offer;
        });
        notices.toStaff(
                offer.getParkingId(),
                "OFFER_ANSWERED",
                "sale.offer.answered",
                notices.name(clientId),
                "accepté",
                title(offer));
        return one(offer);
    }

    /** Refus de la contre-offre, ou retrait d'une offre pas encore traitée. */
    public View refuseOrCancel(UUID clientId, UUID id) {
        PriceOffer offer = ofClient(clientId, id);
        boolean counter = offer.getStatus() == OfferStatus.CONTRE_OFFRE;
        guard(() -> {
            if (counter) {
                offer.refuse();
            } else {
                offer.cancel();
            }
            return offer;
        });
        if (counter) {
            notices.toStaff(
                    offer.getParkingId(),
                    "OFFER_ANSWERED",
                    "sale.offer.answered",
                    notices.name(clientId),
                    "refusé",
                    title(offer));
        }
        return one(offer);
    }

    // ----- établissement -----

    @Transactional(readOnly = true)
    public List<View> forParking(UUID userId, UUID parkingId) {
        parkings.require(userId, parkingId, false);
        return views(offers.findTop100ByParkingIdOrderByCreatedAtDesc(parkingId), true);
    }

    public View accept(UUID userId, UUID parkingId, UUID id) {
        PriceOffer offer = ofParking(userId, parkingId, id);
        guard(() -> {
            offer.accept(validity());
            return offer;
        });
        notices.toClient(
                offer.getClientId(),
                "OFFER_ACCEPTED",
                "sale.offer.accepted",
                SaleNotices.CLIENT_PURCHASES,
                SaleNotices.amount(offer.getAgreedAmount()),
                title(offer));
        return one(offer);
    }

    public View refuse(UUID userId, UUID parkingId, UUID id) {
        PriceOffer offer = ofParking(userId, parkingId, id);
        guard(() -> {
            offer.refuse();
            return offer;
        });
        notices.toClient(
                offer.getClientId(), "OFFER_REFUSED", "sale.offer.refused", SaleNotices.CLIENT_PURCHASES, title(offer));
        return one(offer);
    }

    public View counter(UUID userId, UUID parkingId, UUID id, long amount) {
        PriceOffer offer = ofParking(userId, parkingId, id);
        long listed = listings.saleOf(offer.getListingId()).price();
        guard(() -> {
            offer.counter(amount, listed, responseDeadline());
            return offer;
        });
        notices.toClient(
                offer.getClientId(),
                "OFFER_COUNTER",
                "sale.offer.counter",
                SaleNotices.CLIENT_PURCHASES,
                SaleNotices.amount(amount),
                title(offer));
        return one(offer);
    }

    /** Offres restées sans réponse : expirées et signalées (F-CLI-32). */
    public int expireDue() {
        List<PriceOffer> due = offers.due(clock.instant(), PageRequest.of(0, 100));
        due.forEach(offer -> {
            offer.expire();
            notices.toClient(
                    offer.getClientId(),
                    "OFFER_EXPIRED",
                    "sale.offer.expired",
                    SaleNotices.CLIENT_PURCHASES,
                    title(offer));
            notices.toStaff(offer.getParkingId(), "OFFER_EXPIRED", "sale.offer.expired", title(offer));
        });
        return due.size();
    }

    /**
     * Prix négocié encore valable pour ce client et cette annonce (RG-30, 4.4) : l'offre acceptée la plus récente.
     */
    @Transactional(readOnly = true)
    public java.util.Optional<PriceOffer> agreedPrice(UUID clientId, UUID listingId) {
        return offers.findFirstByClientIdAndListingIdAndStatusOrderByExpiresAtDesc(
                        clientId, listingId, OfferStatus.ACCEPTEE)
                .filter(offer -> offer.priceValid(clock.instant()));
    }

    /** Option C et 4.7 : ce client a-t-il négocié avec cet établissement ? */
    @Transactional(readOnly = true)
    public boolean hasOffered(UUID clientId, UUID parkingId) {
        return offers.existsByClientIdAndParkingId(clientId, parkingId);
    }

    // ----- interne -----

    private View one(PriceOffer offer) {
        var sale = listings.saleOf(offer.getListingId());
        return view(offer, sale.title(), sale.price(), null);
    }

    private List<View> views(List<PriceOffer> found, boolean withClient) {
        Map<UUID, String> names = withClient
                ? notices.names(
                        found.stream().map(PriceOffer::getClientId).distinct().toList())
                : Map.of();
        Map<UUID, String> titles = listings.titles(
                found.stream().map(PriceOffer::getListingId).distinct().toList());
        return found.stream()
                .map(offer -> view(
                        offer, titles.get(offer.getListingId()), listedPrice(offer), names.get(offer.getClientId())))
                .toList();
    }

    private long listedPrice(PriceOffer offer) {
        try {
            return listings.saleOf(offer.getListingId()).price();
        } catch (ApiException ex) {
            return 0;
        }
    }

    private View view(PriceOffer offer, String title, long listed, String client) {
        return new View(
                offer.getId(),
                offer.getListingId(),
                title,
                client,
                listed,
                offer.getAmount(),
                offer.getCounterAmount(),
                offer.getAgreedAmount(),
                offer.getExpiresAt(),
                offer.getStatus());
    }

    private String title(PriceOffer offer) {
        return listings.titles(List.of(offer.getListingId())).get(offer.getListingId());
    }

    private PriceOffer ofClient(UUID clientId, UUID id) {
        return offers.findById(id)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(SaleErrors::notFound);
    }

    private PriceOffer ofParking(UUID userId, UUID parkingId, UUID id) {
        parkings.require(userId, parkingId, true);
        return offers.findById(id)
                .filter(found -> found.getParkingId().equals(parkingId))
                .orElseThrow(SaleErrors::notFound);
    }

    private Instant responseDeadline() {
        return clock.instant().plus(Duration.ofHours(settings.getInt("sales.offer_expiry_hours")));
    }

    private Instant validity() {
        return clock.instant().plus(Duration.ofHours(settings.getInt("sales.accepted_offer_hours")));
    }

    private static <T> T guard(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (SaleException ex) {
            throw SaleErrors.conflict(ex);
        }
    }
}
