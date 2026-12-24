package sn.parkimarket.listing.infrastructure;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Compteurs de vues par annonce et par jour (F-PRO-65). Aucune donnée personnelle n'y est écrite. */
@Repository
@RequiredArgsConstructor
public class ListingViewRepository {

    public record PerListing(UUID listingId, String title, String type, UUID vehicleId, long views) {}

    public record PerDay(LocalDate day, long views) {}

    private final JdbcClient jdbc;

    public void add(UUID listingId, LocalDate day) {
        jdbc.sql("""
                INSERT INTO listing_view_days (listing_id, day, views) VALUES (:listing, :day, 1)
                ON CONFLICT (listing_id, day) DO UPDATE SET views = listing_view_days.views + 1
                """).param("listing", listingId).param("day", day).update();
    }

    /** Vues de chaque annonce de l'établissement sur [from, to] (jours inclus), les plus vues d'abord. */
    public List<PerListing> perListing(UUID parkingId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT l.id AS listing_id, l.title, l.type, l.vehicle_id,
                               coalesce(sum(v.views), 0) AS views
                        FROM listings l
                        LEFT JOIN listing_view_days v
                               ON v.listing_id = l.id AND v.day BETWEEN :from AND :to
                        WHERE l.parking_id = :parking AND l.deleted_at IS NULL AND l.status <> 'ARCHIVEE'
                        GROUP BY l.id, l.title, l.type, l.vehicle_id
                        ORDER BY views DESC, l.title
                        """)
                .param("parking", parkingId)
                .param("from", from)
                .param("to", to)
                .query(PerListing.class)
                .list();
    }

    /** Vues de tout l'établissement jour par jour sur [from, to]. */
    public List<PerDay> perDay(UUID parkingId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        SELECT v.day, sum(v.views) AS views
                        FROM listing_view_days v JOIN listings l ON l.id = v.listing_id
                        WHERE l.parking_id = :parking AND v.day BETWEEN :from AND :to
                        GROUP BY v.day ORDER BY v.day
                        """)
                .param("parking", parkingId)
                .param("from", from)
                .param("to", to)
                .query(PerDay.class)
                .list();
    }
}
