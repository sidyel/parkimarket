package sn.parkimarket.listing.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import sn.parkimarket.TestcontainersConfiguration;

/** ENF-01 : recherche sous 1 s au 95e centile avec 10 000 annonces. Exécuté par la CI. */
@Tag("perf")
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SearchPerformanceIT {

    private static final int LISTINGS = 10_000;

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @AfterEach
    void clear() {
        SearchData.clear(jdbc);
    }

    @Test
    void enf01_searchStaysUnderOneSecondWithTenThousandListings() throws Exception {
        SearchData.establishment(jdbc, "Dakar", "parc-perf", true);
        jdbc.sql("""
                INSERT INTO vehicles (parking_id, model_id, year, plate_number, unregistered, fuel, gearbox, status)
                SELECT p.id, m.id, 2000 + n % 26, 'PF' || n, false, 'DIESEL', 'MANUELLE', 'DISPONIBLE'
                FROM generate_series(1, :count) n, parkings p, models m
                WHERE p.slug = 'parc-perf' AND m.name = 'Hiace'
                """).param("count", LISTINGS).update();
        jdbc.sql("""
                INSERT INTO listings (vehicle_id, parking_id, type, status, title, short_code, published_at)
                SELECT v.id, v.parking_id, 'LOCATION', 'PUBLIEE', 'Toyota Hiace ' || v.plate_number,
                       substr(md5(v.plate_number), 1, 8), now()
                FROM vehicles v
                """).update();
        jdbc.sql("""
                INSERT INTO rental_terms (listing_id, price_per_day, min_days, max_days)
                SELECT id, 10000 + (random() * 90000)::int, 1, 30 FROM listings
                """).update();
        jdbc.sql("ANALYZE").update();

        List<Long> durations = new ArrayList<>();
        String[] queries = {"", "?city=dakar&sort=PRICE_ASC", "?priceMin=20000&priceMax=50000&page=3", "?q=PF12"};
        for (int round = 0; round < 10; round++) {
            for (String query : queries) {
                long start = System.nanoTime();
                mvc.perform(get(java.net.URI.create("/api/v1/public/listings" + query)))
                        .andExpect(status().isOk());
                durations.add((System.nanoTime() - start) / 1_000_000);
            }
        }
        Collections.sort(durations);
        assertThat(durations.get(durations.size() * 95 / 100)).isLessThan(1000);
    }
}
