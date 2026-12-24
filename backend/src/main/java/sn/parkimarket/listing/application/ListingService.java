package sn.parkimarket.listing.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.listing.application.ListingViews.View;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.ListingOption;
import sn.parkimarket.listing.domain.ListingSeason;
import sn.parkimarket.listing.domain.ListingStatus;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.listing.domain.RentalTerms;
import sn.parkimarket.listing.domain.SaleTerms;
import sn.parkimarket.listing.domain.VehicleCondition;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.listing.infrastructure.RentalTermsRepository;
import sn.parkimarket.listing.infrastructure.SaleTermsRepository;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.vehicle.application.VehicleViews;
import sn.parkimarket.vehicle.domain.VehiclePhoto;
import sn.parkimarket.vehicle.domain.VehicleStatus;

/** Annonces d'un établissement, par son propriétaire (F-PRO-20, 21, 24). Tout accès est contrôlé (SEC-03). */
@Service
@RequiredArgsConstructor
@Transactional
public class ListingService {

    private static final String CODE_ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789";
    private static final int CODE_LENGTH = 6;

    private final ListingRepository listings;
    private final RentalTermsRepository rentals;
    private final SaleTermsRepository sales;
    private final ListingViews views;
    private final VehicleViews vehicles;
    private final ParkingAccess parkings;
    private final SettingService settings;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public record Rental(
            long pricePerDay,
            Long pricePerWeek,
            Long pricePerMonth,
            Long chauffeurPricePerDay,
            Long deposit,
            Integer minDays,
            Integer maxDays,
            List<ListingOption> options,
            List<ListingSeason> seasons) {

        public Rental(
                long pricePerDay,
                Long pricePerWeek,
                Long pricePerMonth,
                Long chauffeurPricePerDay,
                Long deposit,
                Integer minDays,
                Integer maxDays,
                List<ListingOption> options) {
            this(
                    pricePerDay,
                    pricePerWeek,
                    pricePerMonth,
                    chauffeurPricePerDay,
                    deposit,
                    minDays,
                    maxDays,
                    options,
                    null);
        }
    }

    public record Sale(
            long price,
            boolean negotiable,
            VehicleCondition condition,
            Integer warrantyMonths,
            String maintenanceHistory,
            Long depositAmount) {}

    /** @param title {@code null} ou vide pour le titre généré */
    public record Content(String title, String description, Rental rental, Sale sale) {}

    @Transactional(readOnly = true)
    public List<View> list(UUID ownerId, UUID parkingId) {
        parkings.require(ownerId, parkingId, false);
        return listings.findByParkingIdAndStatusNotOrderByCreatedAtDesc(parkingId, ListingStatus.ARCHIVEE).stream()
                .map(views::of)
                .toList();
    }

    @Transactional(readOnly = true)
    public View get(UUID ownerId, UUID id) {
        return views.of(owned(ownerId, id, false));
    }

    public View create(UUID ownerId, UUID vehicleId, ListingType type, Content content) {
        UUID parkingId = vehicles.byId(vehicleId).vehicle().getParkingId();
        parkings.require(ownerId, parkingId, true);
        if (listings.findByVehicleIdAndStatusNot(vehicleId, ListingStatus.ARCHIVEE).stream()
                .anyMatch(existing -> existing.getType() == type)) {
            throw duplicate();
        }
        Listing listing =
                new Listing(vehicleId, parkingId, type, views.generatedTitle(vehicleId, parkingId), shortCode());
        String custom = blankToNull(content.title());
        listing.describe(
                custom == null ? listing.getTitle() : custom, custom != null, blankToNull(content.description()));
        try {
            listings.saveAndFlush(listing);
        } catch (DataIntegrityViolationException ex) {
            throw duplicate();
        }
        applyTerms(listing, content, false);
        return views.of(listings.saveAndFlush(listing));
    }

    public View update(UUID ownerId, UUID id, Content content) {
        Listing listing = owned(ownerId, id, true);
        ListingErrors.transition(listing::edited);
        boolean held = listing.getStatus() == ListingStatus.PUBLIEE
                && !parkings.info(listing.getParkingId()).verified();
        String custom = blankToNull(content.title());
        String description = blankToNull(content.description());
        String generated = views.generatedTitle(listing.getVehicleId(), listing.getParkingId());
        String title = custom == null ? generated : custom;
        if (!held) {
            listing.withdrawPendingText();
            listing.describe(title, custom != null, description);
        } else if (title.equals(listing.getTitle()) && Objects.equals(description, listing.getDescription())) {
            listing.withdrawPendingText();
        } else {
            listing.proposeText(custom, description);
        }
        applyTerms(listing, content, held);
        return views.of(listings.saveAndFlush(listing));
    }

    /** Publie, ou envoie en modération pour un établissement sans badge (F-PRO-24). */
    public View submit(UUID ownerId, UUID id) {
        Listing listing = owned(ownerId, id, true);
        VehicleViews.View vehicle = vehicles.byId(listing.getVehicleId());
        List<ListingViews.Missing> missing = views.missing(listing.getType(), vehicle);
        if (!missing.isEmpty()) {
            throw ListingErrors.conflict(ListingErrors.INCOMPLETE, "Il manque : " + missing + ".");
        }
        if (vehicle.vehicle().getStatus() == VehicleStatus.VENDU) {
            throw ListingErrors.conflict(ListingErrors.INVALID_TRANSITION, "Ce véhicule est vendu.");
        }
        boolean trusted = parkings.info(listing.getParkingId()).verified();
        ListingErrors.transition(() -> listing.submit(trusted, clock.instant()));
        listing.publishPhotos(vehicle.photos().stream().map(VehiclePhoto::getId).toList());
        return views.of(listings.saveAndFlush(listing));
    }

    public View suspend(UUID ownerId, UUID id) {
        Listing listing = owned(ownerId, id, true);
        ListingErrors.transition(listing::suspendByOwner);
        return views.of(listings.saveAndFlush(listing));
    }

    public void archive(UUID ownerId, UUID id) {
        Listing listing = owned(ownerId, id, true);
        ListingErrors.transition(listing::archive);
    }

    private Listing owned(UUID ownerId, UUID id, boolean write) {
        Listing listing = listings.findByIdAndDeletedAtIsNull(id).orElseThrow(ListingErrors::notFound);
        parkings.require(ownerId, listing.getParkingId(), write);
        return listing;
    }

    /**
     * Les prix changent tout de suite. Les textes libres des prix (historique, noms d'options) ne changent pas
     * tant qu'une annonce sans badge est en ligne : ils échapperaient à la modération.
     */
    private void applyTerms(Listing listing, Content content, boolean held) {
        if (listing.getType() == ListingType.LOCATION) {
            applyRental(listing, content.rental(), held);
        } else {
            applySale(listing, content.sale(), held);
        }
    }

    private void applyRental(Listing listing, Rental rental, boolean held) {
        if (rental == null) {
            throw ListingErrors.invalid("rental");
        }
        int min = rental.minDays() == null ? settings.getInt("rental.default_min_days") : rental.minDays();
        int max = rental.maxDays() == null ? Math.max(min, settings.getInt("rental.max_days")) : rental.maxDays();
        if (max < min) {
            throw ListingErrors.invalid("maxDays");
        }
        List<ListingOption> options = rental.options() == null ? List.of() : rental.options();
        if (options.size() > settings.getInt("listings.max_options")) {
            throw ListingErrors.invalid("options");
        }
        if (held && !labels(options).equals(labels(listing.getOptions()))) {
            throw locked();
        }
        listing.changeOptions(options);
        // F-PRO-23 : sans la liste, les périodes existantes ne changent pas.
        if (rental.seasons() != null) {
            applySeasons(listing, rental.seasons(), held);
        }
        rentals.save(new RentalTerms(
                listing.getId(),
                rental.pricePerDay(),
                rental.pricePerWeek(),
                rental.pricePerMonth(),
                rental.chauffeurPricePerDay(),
                rental.deposit(),
                min,
                max));
    }

    /**
     * F-PRO-23 : périodes de tarif saisonnier. Les prix changent tout de suite ; le nom, texte libre, suit la règle des
     * options. Jamais de chevauchement (aussi garanti par la base) ; la liste est enregistrée triée par date.
     */
    private void applySeasons(Listing listing, List<ListingSeason> asked, boolean held) {
        if (asked.size() > settings.getInt("listings.max_seasons")) {
            throw ListingErrors.invalid("seasons");
        }
        List<ListingSeason> seasons = asked.stream()
                .map(season -> new ListingSeason(
                        blankToNull(season.name()), season.startsOn(), season.endsOn(), season.pricePerDay()))
                .sorted(java.util.Comparator.comparing(ListingSeason::startsOn))
                .toList();
        for (int i = 0; i < seasons.size(); i++) {
            ListingSeason season = seasons.get(i);
            if (season.endsOn().isBefore(season.startsOn()) || season.pricePerDay() < 1) {
                throw ListingErrors.invalid("seasons");
            }
            if (i > 0 && !seasons.get(i - 1).endsOn().isBefore(season.startsOn())) {
                throw ListingErrors.conflict(
                        ListingErrors.SEASON_OVERLAP, "Deux périodes de tarif saisonnier se chevauchent.");
            }
        }
        List<String> names =
                seasons.stream().map(season -> String.valueOf(season.name())).toList();
        List<String> current = listing.getSeasons().stream()
                .map(season -> String.valueOf(season.name()))
                .toList();
        if (held && !names.equals(current)) {
            throw locked();
        }
        // Vider puis réécrire : une mise à jour position par position pourrait croiser deux périodes.
        listing.changeSeasons(List.of());
        listings.saveAndFlush(listing);
        listing.changeSeasons(seasons);
    }

    private void applySale(Listing listing, Sale sale, boolean held) {
        if (sale == null) {
            throw ListingErrors.invalid("sale");
        }
        String history = blankToNull(sale.maintenanceHistory());
        if (held) {
            String current = sales.findById(listing.getId())
                    .map(SaleTerms::getMaintenanceHistory)
                    .orElse(null);
            if (!Objects.equals(history, current)) {
                throw locked();
            }
        }
        sales.save(new SaleTerms(
                listing.getId(),
                sale.price(),
                sale.negotiable(),
                sale.condition(),
                sale.warrantyMonths(),
                history,
                sale.depositAmount()));
    }

    private static List<String> labels(List<ListingOption> options) {
        return options.stream()
                .map(option -> option.name() + "|" + option.pricingUnit())
                .toList();
    }

    private String shortCode() {
        while (true) {
            StringBuilder code = new StringBuilder(CODE_LENGTH);
            for (int i = 0; i < CODE_LENGTH; i++) {
                code.append(CODE_ALPHABET.charAt(random.nextInt(CODE_ALPHABET.length())));
            }
            if (!listings.existsByShortCode(code.toString())) {
                return code.toString();
            }
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }

    private static sn.parkimarket.common.error.ApiException locked() {
        return ListingErrors.conflict(ListingErrors.LOCKED, "Suspendez l'annonce pour modifier ces informations.");
    }

    private static sn.parkimarket.common.error.ApiException duplicate() {
        return ListingErrors.conflict(ListingErrors.DUPLICATE, "Ce véhicule a déjà une annonce de ce type.");
    }

    /** F-ADM-01. */
    public long countPublished() {
        return listings.countPublished();
    }
}
