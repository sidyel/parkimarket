package sn.parkimarket.listing.infrastructure;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.parkimarket.listing.application.SearchCriteria;

/** Lit la vue {@code listing_search}. Les fragments SQL sont constants, les valeurs toujours liées. */
@Repository
@RequiredArgsConstructor
public class ListingSearchRepository {

    private final JdbcClient jdbc;

    public record Row(
            UUID id,
            String type,
            String title,
            String shortCode,
            long price,
            boolean withChauffeur,
            String cityName,
            String districtName,
            String parkingName,
            String parkingSlug,
            boolean verified,
            Integer seats,
            String fuel,
            String gearbox,
            Boolean airConditioning,
            UUID photoId,
            Double distanceKm) {}

    public record ParkingCount(String slug, String name, String cityName, long listings) {}

    public record CityCount(String slug, String name, long rentals, long sales) {}

    /** Établissements populaires : ceux qui ont le plus d'annonces visibles (pas encore d'avis). */
    public List<ParkingCount> topParkings(int limit) {
        return jdbc.sql("""
                        SELECT parking_slug AS slug, parking_name AS name, city_name, count(*) AS listings
                        FROM listing_search
                        GROUP BY parking_slug, parking_name, city_name
                        ORDER BY listings DESC, parking_name
                        LIMIT :limit
                        """).param("limit", limit).query(ParkingCount.class).list();
    }

    public List<CityCount> topCities(int limit) {
        return jdbc.sql("""
                        SELECT city_slug AS slug, city_name AS name,
                               count(*) FILTER (WHERE type = 'LOCATION') AS rentals,
                               count(*) FILTER (WHERE type = 'VENTE') AS sales
                        FROM listing_search
                        GROUP BY city_slug, city_name
                        ORDER BY count(*) DESC, city_name
                        LIMIT :limit
                        """).param("limit", limit).query(CityCount.class).list();
    }

    /** SEO-20 : ce que compte une page ville × catégorie. */
    public record LandingStats(long listings, long establishments, Long minPrice, java.time.Instant updatedAt) {}

    public record LandingRow(
            String type, String categorySlug, String citySlug, long listings, java.time.Instant updatedAt) {}

    /** @param categorySlug {@code null} pour toutes les catégories */
    public LandingStats landingStats(String type, String categorySlug, String citySlug) {
        return jdbc.sql("""
                        SELECT count(*) AS listings, count(DISTINCT s.parking_id) AS establishments,
                               min(s.price) AS min_price, max(l.updated_at) AS updated_at
                        FROM listing_search s JOIN listings l ON l.id = s.id
                        WHERE s.type = :type AND s.city_slug = :city
                          AND (CAST(:category AS text) IS NULL OR s.category_slug = :category)
                        """)
                .param("type", type)
                .param("category", categorySlug)
                .param("city", citySlug)
                .query(LandingStats.class)
                .single();
    }

    /**
     * Les pages ville (toutes catégories) et ville × catégorie qui ont des annonces actives, pour le plan du site
     * (SEO-02, SEO-20). Une location a les deux, une vente seulement la page ville.
     */
    public List<LandingRow> landings() {
        return jdbc.sql("""
                        SELECT s.type, NULL AS category_slug, s.city_slug, count(*) AS listings, max(l.updated_at) AS updated_at
                        FROM listing_search s JOIN listings l ON l.id = s.id
                        GROUP BY s.type, s.city_slug
                        UNION ALL
                        SELECT s.type, s.category_slug, s.city_slug, count(*), max(l.updated_at)
                        FROM listing_search s JOIN listings l ON l.id = s.id
                        WHERE s.type = 'LOCATION' AND s.category_slug IS NOT NULL
                        GROUP BY s.type, s.category_slug, s.city_slug
                        ORDER BY 1, 2 NULLS FIRST, 3
                        """).query(LandingRow.class).list();
    }

    /** @param slug adresse, ou titre pour une annonce (le code court la complète) */
    public record SitemapRow(String type, String slug, String code, java.time.Instant updatedAt) {}

    /** MKT-12 : les annonces visibles, les plus récentes d'abord. */
    public List<java.util.UUID> visibleIds() {
        return jdbc.sql("SELECT s.id FROM listing_search s JOIN listings l ON l.id = s.id ORDER BY l.updated_at DESC")
                .query(java.util.UUID.class)
                .list();
    }

    public List<SitemapRow> sitemapListings() {
        return jdbc.sql("""
                        SELECT s.type, s.title AS slug, s.short_code AS code, l.updated_at
                        FROM listing_search s JOIN listings l ON l.id = s.id
                        ORDER BY l.updated_at DESC
                        """).query(SitemapRow.class).list();
    }

    public List<SitemapRow> sitemapParkings() {
        return jdbc.sql("""
                        SELECT 'ETABLISSEMENT' AS type, s.parking_slug AS slug, NULL AS code, max(l.updated_at) AS updated_at
                        FROM listing_search s JOIN listings l ON l.id = s.id
                        GROUP BY s.parking_slug
                        ORDER BY s.parking_slug
                        """).query(SitemapRow.class).list();
    }

    public long count(SearchCriteria criteria) {
        Where where = where(criteria);
        return jdbc.sql("SELECT count(*) FROM listing_search s" + where.sql)
                .params(where.values)
                .query(Long.class)
                .single();
    }

    /** Distance en kilomètres (formule de haversine) entre la position du visiteur et l'établissement. */
    private static final String DISTANCE_KM = """
            CASE WHEN pk.latitude IS NULL OR pk.longitude IS NULL THEN NULL ELSE
              6371 * 2 * asin(sqrt(least(1,
                power(sin(radians(pk.latitude - :lat) / 2), 2)
                + cos(radians(:lat)) * cos(radians(pk.latitude)) * power(sin(radians(pk.longitude - :lng) / 2), 2))))
            END""";

    public List<Row> page(SearchCriteria criteria, int size) {
        Where where = where(criteria);
        String order = switch (criteria.sort()) {
            case RECENT -> "s.published_at DESC NULLS LAST, s.id";
            case PRICE_ASC -> "s.price, s.published_at DESC NULLS LAST, s.id";
            case PRICE_DESC -> "s.price DESC, s.published_at DESC NULLS LAST, s.id";
            // F-CLI-13 : sans position, ou pour un établissement sans coordonnées, le tri retombe sur les plus
            // récentes.
            case DISTANCE ->
                criteria.byDistance()
                        ? "distance_km NULLS LAST, s.published_at DESC NULLS LAST, s.id"
                        : "s.published_at DESC NULLS LAST, s.id";
        };
        String distance = criteria.byDistance() ? DISTANCE_KM : "CAST(NULL AS double precision)";
        if (criteria.byDistance()) {
            where.values.put("lat", criteria.latitude());
            where.values.put("lng", criteria.longitude());
        }
        where.values.put("size", size);
        where.values.put("offset", (long) (criteria.page() - 1) * size);
        String select = """
                SELECT s.id, s.type, s.title, s.short_code, s.price, s.with_chauffeur, s.city_name,
                       s.district_name, s.parking_name, s.parking_slug, s.verified, s.seats, s.fuel,
                       s.gearbox, s.air_conditioning,
                       (SELECT lp.photo_id FROM listing_photos lp
                         WHERE lp.listing_id = s.id ORDER BY lp.position LIMIT 1) AS photo_id,
                """;
        String from = " AS distance_km FROM listing_search s JOIN parkings pk ON pk.id = s.parking_id";
        return jdbc.sql(select + distance + from + where.sql + " ORDER BY " + order + " LIMIT :size OFFSET :offset")
                .params(where.values)
                .query(Row.class)
                .list();
    }

    /** Une annonce correspondant à une recherche (F-CLI-17). */
    public record Match(UUID id, String title, String shortCode, long price, String cityName) {}

    /** Annonces visibles qui correspondent à la recherche et ont été publiées après {@code after}, jusqu'à {@code until}. */
    public List<Match> publishedBetween(
            SearchCriteria criteria, java.time.Instant after, java.time.Instant until, int size) {
        Where where = where(criteria);
        where.values.put("after", java.sql.Timestamp.from(after));
        where.values.put("until", java.sql.Timestamp.from(until));
        where.values.put("size", size);
        return jdbc.sql("""
                        SELECT s.id, s.title, s.short_code, s.price, s.city_name
                        FROM listing_search s""" + where.sql
                        + " AND s.published_at > :after AND s.published_at <= :until"
                        + " ORDER BY s.published_at DESC, s.id LIMIT :size")
                .params(where.values)
                .query(Match.class)
                .list();
    }

    private record Where(String sql, Map<String, Object> values) {}

    private static Where where(SearchCriteria criteria) {
        List<String> clauses = new ArrayList<>();
        Map<String, Object> values = new HashMap<>();
        clauses.add("s.type = :type");
        values.put("type", criteria.type().name());
        add(clauses, values, "s.parking_slug = :parking", "parking", criteria.parkingSlug());
        add(clauses, values, "s.city_slug = :city", "city", criteria.citySlug());
        add(clauses, values, "s.district_slug = :district", "district", criteria.districtSlug());
        add(clauses, values, "s.brand_id = :brand", "brand", criteria.brandId());
        add(clauses, values, "s.model_id = :model", "model", criteria.modelId());
        add(clauses, values, "s.year >= :yearMin", "yearMin", criteria.yearMin());
        add(clauses, values, "s.year <= :yearMax", "yearMax", criteria.yearMax());
        add(clauses, values, "s.price >= :priceMin", "priceMin", criteria.priceMin());
        add(clauses, values, "s.price <= :priceMax", "priceMax", criteria.priceMax());
        add(clauses, values, "s.fuel = :fuel", "fuel", criteria.fuel());
        add(clauses, values, "s.gearbox = :gearbox", "gearbox", criteria.gearbox());
        add(clauses, values, "s.seats >= :seats", "seats", criteria.seatsMin());
        if (criteria.categorySlugs() != null && !criteria.categorySlugs().isEmpty()) {
            add(clauses, values, "s.category_slug IN (:categories)", "categories", criteria.categorySlugs());
        }
        if (criteria.withChauffeur()) {
            clauses.add("s.with_chauffeur");
        }
        if (criteria.airConditioning()) {
            clauses.add("s.air_conditioning");
        }
        if (criteria.keyword() != null && !criteria.keyword().isBlank()) {
            String escaped = criteria.keyword()
                    .strip()
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_");
            add(clauses, values, "s.title ILIKE :keyword", "keyword", "%" + escaped + "%");
        }
        return new Where(" WHERE " + String.join(" AND ", clauses), values);
    }

    private static void add(
            List<String> clauses, Map<String, Object> values, String clause, String name, Object value) {
        if (value != null) {
            clauses.add(clause);
            values.put(name, value);
        }
    }
}
