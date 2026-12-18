package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;

/** SEO-06 : annonce retirée conservée 90 jours avec « Plus disponible » ou « Vendu », puis 410. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class RemovedListingIT extends SaleSupport {

    String code() {
        return jdbc.sql("SELECT short_code FROM listings WHERE id = :id")
                .param("id", sale)
                .query(String.class)
                .single();
    }

    String availability() throws Exception {
        return getJson("/api/v1/public/listings/code/" + code(), token(CLIENT))
                .get("availability")
                .asString();
    }

    void archived(int daysAgo) {
        jdbc.sql(
                        "UPDATE listings SET status = 'ARCHIVEE', updated_at = now() - make_interval(days => :d) WHERE id = :id")
                .param("d", daysAgo)
                .param("id", sale)
                .update();
    }

    @Test
    void seo06_aListingOnlineIsAvailable() throws Exception {
        assertThat(availability()).isEqualTo("AVAILABLE");
    }

    @Test
    void seo06_aRemovedListingStaysOnlineForNinetyDaysThen410() throws Exception {
        archived(10);
        assertThat(availability()).isEqualTo("REMOVED");
        archived(89);
        assertThat(availability()).isEqualTo("REMOVED");
        archived(91);
        mvc.perform(get("/api/v1/public/listings/code/" + code())).andExpect(status().isGone());
    }

    @Test
    void seo06_aSoldVehicleIsShownAsSold() throws Exception {
        archived(3);
        jdbc.sql("UPDATE vehicles SET status = 'VENDU'").update();
        assertThat(availability()).isEqualTo("SOLD");
    }

    @Test
    void seo06_theDurationComesFromTheSettings() throws Exception {
        jdbc.sql("UPDATE settings SET value = '5' WHERE key = 'seo.removed_days'")
                .update();
        archived(6);
        mvc.perform(get("/api/v1/public/listings/code/" + code())).andExpect(status().isGone());
        jdbc.sql("UPDATE settings SET value = '90' WHERE key = 'seo.removed_days'")
                .update();
    }

    @Test
    void seo06_aSuspendedOrUnknownListingIsStill404() throws Exception {
        jdbc.sql("UPDATE listings SET status = 'SUSPENDUE'").update();
        mvc.perform(get("/api/v1/public/listings/code/" + code())).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/public/listings/code/zzzzzz")).andExpect(status().isNotFound());
    }
}
