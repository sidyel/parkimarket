package sn.parkimarket.listing.application;

import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.ReferentialService;
import sn.parkimarket.admin.application.SeoService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.admin.domain.Referential;
import sn.parkimarket.admin.domain.ReferentialType;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository;

/**
 * SEO-20 : une page par ville et par catégorie, avec l'inventaire réel, un texte d'introduction construit sur ses
 * vraies données (nombre d'annonces, établissements, prix de départ) et une FAQ. Elle n'est indexée qu'à partir
 * du seuil réglable {@code seo.city_category.min_listings}.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LandingService {

    private final ListingSearchRepository repository;
    private final ReferentialService referentials;
    private final SettingService settings;
    private final SeoService seo;

    public record Landing(
            String type,
            String cityName,
            String citySlug,
            String categoryName,
            String categorySlug,
            long listings,
            long establishments,
            Long minPrice,
            boolean indexable,
            String intro,
            String path) {}

    /** @param type {@code location} ou {@code vente}, comme dans l'adresse */
    public static String path(String type, String categorySlug, String citySlug) {
        return "/" + (type.equals("VENTE") || type.equals("vente") ? "vente" : "location") + "/" + categorySlug + "/"
                + citySlug;
    }

    /** @return vide si la ville, la catégorie ou le type n'existent pas */
    public java.util.Optional<Landing> of(String typeSegment, String categorySlug, String citySlug) {
        String type = switch (typeSegment) {
            case "location" -> "LOCATION";
            case "vente" -> "VENTE";
            default -> null;
        };
        Referential city = find(ReferentialType.CITIES, citySlug);
        Referential category = find(ReferentialType.CATEGORIES, categorySlug);
        if (type == null || city == null || category == null) {
            return java.util.Optional.empty();
        }
        var stats = repository.landingStats(type, categorySlug, citySlug);
        boolean sale = type.equals("VENTE");
        String template = sale ? "city_category_sale" : "city_category_rent";
        Map<String, String> values = Map.of(
                "categorie",
                category.getName(),
                "lieu",
                "à " + city.getName(),
                "ville",
                city.getName(),
                "annonces",
                stats.listings() + (stats.listings() > 1 ? " annonces" : " annonce"),
                "etablissements",
                stats.establishments() + (stats.establishments() > 1 ? " établissements" : " établissement"),
                "prix",
                stats.minPrice() == null ? "" : amount(stats.minPrice()),
                "site",
                seo.config().siteName());
        String intro = fill(settings.getText("seo." + template + ".intro").orElse(""), values);
        return java.util.Optional.of(new Landing(
                type,
                city.getName(),
                citySlug,
                category.getName(),
                categorySlug,
                stats.listings(),
                stats.establishments(),
                stats.minPrice(),
                stats.listings() >= settings.getInt("seo.city_category.min_listings"),
                stats.listings() == 0 ? "" : intro,
                path(type, categorySlug, citySlug)));
    }

    private Referential find(ReferentialType type, String slug) {
        List<Referential> all = referentials.list(type, null);
        return all.stream()
                .filter(item -> slug.equals(item.getSlug()))
                .findFirst()
                .orElse(null);
    }

    static String fill(String template, Map<String, String> values) {
        String text = template;
        for (var entry : values.entrySet()) {
            text = text.replace("{" + entry.getKey() + "}", entry.getValue());
        }
        return text;
    }

    static String amount(long value) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value).replace('\u202f', '\u00a0') + "\u00a0FCFA";
    }
}
