package sn.parkimarket.listing.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.listing.application.ListingViews.View;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingStatus;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.parking.application.PublicParkingService;
import sn.parkimarket.vehicle.domain.VehicleStatus;

/** Consultation publique : seules les annonces visibles existent (RG-04). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PublicListingService {

    private final ListingRepository listings;
    private final ListingViews views;
    private final PublicParkingService parkings;
    private final RentalPolicyService policies;
    private final ReferentialService referentials;
    private final SettingService settings;
    private final Clock clock;

    public record Fiche(
            View view,
            PublicParkingService.Page parking,
            RentalPolicyService.Terms conditions,
            String categoryName,
            String categorySlug,
            List<String> equipments,
            Availability availability) {}

    /** SEO-06 : une annonce retirée reste consultable un temps, avec « Plus disponible » ou « Vendu ». */
    public enum Availability {
        AVAILABLE,
        REMOVED,
        SOLD
    }

    /** Annonce citée par un message (F-CLI-52) : son établissement et son titre. */
    public record Context(UUID id, UUID parkingId, String title) {}

    /** Annonce visible : on peut écrire à l'établissement à son sujet. */
    public Context visibleContext(UUID id) {
        Listing listing = listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound);
        if (!listings.isVisible(id)) {
            throw ListingErrors.notFound();
        }
        return new Context(id, listing.getParkingId(), listing.getTitle());
    }

    public Context context(UUID id) {
        Listing listing = listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound);
        return new Context(id, listing.getParkingId(), listing.getTitle());
    }

    /** Annonce de vente visible : ce qu'il faut pour un essai, une offre ou un blocage (F-CLI-31 à F-CLI-33). */
    public record SaleContext(
            UUID id,
            UUID parkingId,
            UUID vehicleId,
            String title,
            long price,
            boolean negotiable,
            Long depositAmount) {}

    public SaleContext saleOf(UUID id) {
        Listing listing = listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound);
        if (!listings.isVisible(id)) {
            throw ListingErrors.notFound();
        }
        var terms = views.of(listing).sale();
        if (terms == null) {
            throw ListingErrors.notFound();
        }
        return new SaleContext(
                id,
                listing.getParkingId(),
                listing.getVehicleId(),
                listing.getTitle(),
                terms.getPrice(),
                terms.isNegotiable(),
                terms.getDepositAmount());
    }

    public int compareLimit() {
        return settings.getInt("compare.max_vehicles");
    }

    /**
     * F-CLI-18 : jusqu'à N véhicules côte à côte (N est un réglage), toujours de la même offre (location avec location,
     * vente avec vente). Une annonce qui n'est plus en ligne est simplement absente du résultat, pour qu'un favori
     * retiré ne casse pas la comparaison.
     */
    public List<Fiche> compare(List<UUID> ids) {
        List<UUID> distinct = ids == null ? List.of() : ids.stream().distinct().toList();
        int max = settings.getInt("compare.max_vehicles");
        if (distinct.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ListingErrors.COMPARE_EMPTY, "Aucun véhicule à comparer.");
        }
        if (distinct.size() > max) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ListingErrors.COMPARE_LIMIT,
                    "Vous pouvez comparer " + max + " véhicules au plus.");
        }
        List<Fiche> found =
                distinct.stream().filter(this::isVisibleListing).map(this::byId).toList();
        if (found.stream()
                        .map(fiche -> fiche.view().listing().getType())
                        .distinct()
                        .count()
                > 1) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ListingErrors.COMPARE_TYPE,
                    "Comparez des locations entre elles, ou des ventes entre elles.");
        }
        return found;
    }

    /** Une annonce en ligne : on peut la signaler, la mettre en favori ou lui écrire. */
    public boolean isVisibleListing(UUID id) {
        return listings.findByIdAndDeletedAtIsNull(id).isPresent() && listings.isVisible(id);
    }

    /** F-ADM-22 : l'établissement d'une annonce, même retirée. */
    public java.util.Optional<UUID> parkingOf(UUID id) {
        return listings.findByIdAndDeletedAtIsNull(id).map(Listing::getParkingId);
    }

    /** Chemin public de l'annonce, pour les listes de favoris. */
    public String pathOf(UUID id) {
        return byId(id).view().path();
    }

    public java.util.Map<UUID, String> titles(java.util.Collection<UUID> ids) {
        return listings.findAllById(ids).stream()
                .collect(java.util.stream.Collectors.toMap(Listing::getId, Listing::getTitle));
    }

    public Fiche byId(UUID id) {
        return fiche(listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound));
    }

    /** Le code court identifie l'annonce même si son titre, donc son adresse, a changé (SEO-02). */
    public Fiche byCode(String code) {
        Listing listing = listings.findByShortCodeAndDeletedAtIsNull(code).orElseThrow(ListingErrors::notFound);
        if (listings.isVisible(listing.getId())) {
            return fiche(listing, Availability.AVAILABLE);
        }
        // SEO-06 : seule une annonce fermée par son établissement ou par une vente est conservée, 90 jours.
        if (listing.getStatus() != ListingStatus.ARCHIVEE) {
            throw ListingErrors.notFound();
        }
        Instant retiredAt = listing.getUpdatedAt();
        if (retiredAt.plus(Duration.ofDays(settings.getInt("seo.removed_days"))).isBefore(clock.instant())) {
            throw new ApiException(HttpStatus.GONE, ListingErrors.GONE, "Cette annonce n'existe plus.");
        }
        boolean sold = views.of(listing).vehicle().vehicle().getStatus() == VehicleStatus.VENDU;
        return fiche(listing, sold ? Availability.SOLD : Availability.REMOVED);
    }

    private Fiche fiche(Listing listing) {
        if (!listings.isVisible(listing.getId())) {
            throw ListingErrors.notFound();
        }
        return fiche(listing, Availability.AVAILABLE);
    }

    private Fiche fiche(Listing listing, Availability availability) {
        View view = views.of(listing);
        var vehicle = view.vehicle().vehicle();
        UUID categoryId = vehicle.getCategoryId() != null
                ? vehicle.getCategoryId()
                : vehicle.getModelId() == null
                        ? null
                        : referentials
                                .modelInfo(vehicle.getModelId())
                                .orElseThrow()
                                .categoryId();
        var category = referentials.list(ReferentialType.CATEGORIES, null).stream()
                .filter(item -> item.getId().equals(categoryId))
                .findFirst()
                .orElse(null);
        return new Fiche(
                view,
                parkings.of(listing.getParkingId()),
                view.rental() == null ? null : policies.of(listing.getParkingId()),
                category == null ? null : category.getName(),
                category == null ? null : category.getSlug(),
                referentials.list(ReferentialType.EQUIPMENTS, null).stream()
                        .filter(item -> vehicle.getEquipmentIds().contains(item.getId()))
                        .map(item -> item.getName())
                        .toList(),
                availability);
    }
}
