package sn.parkimarket.listing.api;

import org.springframework.jdbc.core.simple.JdbcClient;

/** Annonces publiées posées directement en base, pour les tests de recherche. */
public final class SearchData {

    private SearchData() {}

    public static void establishment(JdbcClient jdbc, String city, String slug, boolean verified) {
        jdbc.sql("""
                INSERT INTO users (first_name, last_name, phone, password_hash, status)
                VALUES ('Awa', 'Diop', :phone, 'x', 'ACTIF')
                """)
                .param("phone", "+22177" + Math.abs(slug.hashCode() % 10_000_000))
                .update();
        jdbc.sql("""
                INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status, verified, accepts_cash)
                SELECT u.id, 'PARKING', :slug, :slug, '+221338000000', c.id, 'VALIDE', :verified, true
                FROM users u, cities c WHERE u.phone = :phone AND c.name = :city
                """)
                .param("slug", slug)
                .param("verified", verified)
                .param("city", city)
                .param("phone", "+22177" + Math.abs(slug.hashCode() % 10_000_000))
                .update();
    }

    public static void listing(
            JdbcClient jdbc,
            String parking,
            String model,
            String type,
            String title,
            long price,
            int year,
            String fuel,
            String gearbox,
            boolean airConditioning,
            Long chauffeurPrice) {
        String code = Long.toString(System.nanoTime() % 2_000_000_000L, 36);
        String vehicle = jdbc.sql("""
                        INSERT INTO vehicles (parking_id, model_id, year, plate_number, unregistered, fuel, gearbox,
                                              air_conditioning, seats, status)
                        SELECT p.id, m.id, :year, :plate, false, :fuel, :gearbox, :ac,
                               CASE WHEN m.name = 'Hiace' THEN 14 ELSE 5 END, 'DISPONIBLE'
                        FROM parkings p, models m WHERE p.slug = :parking AND m.name = :model
                        RETURNING CAST(id AS text)
                        """)
                .param("year", year)
                .param("plate", code.toUpperCase())
                .param("fuel", fuel)
                .param("gearbox", gearbox)
                .param("ac", airConditioning)
                .param("parking", parking)
                .param("model", model)
                .query(String.class)
                .single();
        String listing = jdbc.sql("""
                        INSERT INTO listings (vehicle_id, parking_id, type, status, title, short_code, published_at)
                        SELECT v.id, v.parking_id, :type, 'PUBLIEE', :title, :code, now()
                        FROM vehicles v WHERE CAST(v.id AS text) = :vehicle
                        RETURNING CAST(id AS text)
                        """)
                .param("type", type)
                .param("title", title)
                .param("code", code)
                .param("vehicle", vehicle)
                .query(String.class)
                .single();
        if (type.equals("LOCATION")) {
            jdbc.sql("""
                    INSERT INTO rental_terms (listing_id, price_per_day, chauffeur_price_per_day, min_days, max_days)
                    VALUES (CAST(:id AS uuid), :price, CAST(:chauffeur AS bigint), 1, 30)
                    """)
                    .param("id", listing)
                    .param("price", price)
                    .param("chauffeur", chauffeurPrice)
                    .update();
        } else {
            jdbc.sql("INSERT INTO sale_terms (listing_id, price) VALUES (CAST(:id AS uuid), :price)")
                    .param("id", listing)
                    .param("price", price)
                    .update();
        }
    }

    public static void clear(JdbcClient jdbc) {
        for (String table : new String[] {
            "cash_blocks",
            "spot_bookings",
            "spot_subscriptions",
            "parking_spots",
            "parking_zones",
            "commissions",
            "admin_alerts",
            "refunds",
            "payments",
            "payment_webhook_events",
            "reservations",
            "listings",
            "vehicles",
            "parkings",
            "users"
        }) {
            jdbc.sql("DELETE FROM " + table).update();
        }
    }
}
