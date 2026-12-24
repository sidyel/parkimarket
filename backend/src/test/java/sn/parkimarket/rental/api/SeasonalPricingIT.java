package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;

/** F-PRO-23, RG-13 : tarifs saisonniers, sans chevauchement, figés à la réservation. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SeasonalPricingIT extends MoneyIT {

    private Map<String, Object> season(int fromOffset, int toOffset, long price) {
        Map<String, Object> season = new LinkedHashMap<>();
        season.put("name", "Magal");
        season.put("startsOn", DAY.plusDays(fromOffset).toString());
        season.put("endsOn", DAY.plusDays(toOffset).toString());
        season.put("pricePerDay", price);
        return season;
    }

    /** Jour 25 000, semaine 140 000, avec les périodes données. */
    private ResultActions save(List<Map<String, Object>> seasons) throws Exception {
        Map<String, Object> rental = new LinkedHashMap<>();
        rental.put("pricePerDay", 25_000);
        rental.put("pricePerWeek", 140_000);
        rental.put("seasons", seasons);
        return mvc.perform(put("/api/v1/owner/listings/" + listing)
                .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("rental", rental))));
    }

    private long quote(int days) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("listingId", listing);
        body.put("start", DAY.atTime(8, 0).toString());
        body.put("end", DAY.plusDays(days).atTime(8, 0).toString());
        body.put("withChauffeur", false);
        body.put("paymentMode", "ESPECES");
        String text = mvc.perform(post("/api/v1/me/reservations/quote")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(text).get("totalAmount").asLong();
    }

    @Test
    void fPro23_tenDaysWithThreeInSeasonCost245000() throws Exception {
        save(List.of(season(2, 4, 35_000))).andExpect(status().isOk());

        assertThat(quote(10)).isEqualTo(245_000);
        // Sans la saison : 10 jours au forfait semaine au prorata (RG-13), 140 000 × 10 / 7.
        save(List.of()).andExpect(status().isOk());
        assertThat(quote(10)).isEqualTo(200_000);
    }

    @Test
    void fPro23_twoOverlappingPeriodsOfTheSameListingAreRefused() throws Exception {
        save(List.of(season(2, 5, 35_000), season(5, 8, 40_000)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SEASON_OVERLAP"));
        // Aucune période n'a été enregistrée.
        assertThat(count("SELECT count(*) FROM listing_seasons")).isZero();
        // Des périodes qui se touchent sans se recouvrir sont acceptées.
        save(List.of(season(2, 4, 35_000), season(5, 8, 40_000))).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM listing_seasons")).isEqualTo(2);
    }

    @Test
    void fPro23_theDatabaseAlsoRefusesAnOverlap() {
        save2();
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.sql("""
                        INSERT INTO listing_seasons (listing_id, position, starts_on, ends_on, price_per_day)
                        VALUES (:listing, 1, :from, :to, 50000)
                        """)
                        .param("listing", listing)
                        .param("from", DAY.plusDays(3))
                        .param("to", DAY.plusDays(6))
                        .update())
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }

    private void save2() {
        jdbc.sql("""
                INSERT INTO listing_seasons (listing_id, position, starts_on, ends_on, price_per_day)
                VALUES (:listing, 0, :from, :to, 35000)
                """)
                .param("listing", listing)
                .param("from", DAY.plusDays(2))
                .param("to", DAY.plusDays(4))
                .update();
    }

    @Test
    void fPro23_theReservationKeepsItsPriceWhenTheSeasonChangesLater() throws Exception {
        save(List.of(season(2, 4, 35_000))).andExpect(status().isOk());
        String reservation = book(token(CLIENT), "ESPECES", 0, 10)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(245_000))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = json.readTree(reservation).get("id").asString();

        // L'établissement double le prix de saison, puis supprime la période.
        save(List.of(season(2, 4, 70_000))).andExpect(status().isOk());
        save(List.of()).andExpect(status().isOk());

        assertThat(count("SELECT total_amount FROM reservations WHERE id = CAST('" + id + "' AS uuid)"))
                .isEqualTo(245_000);
        // Le tarif figé garde le prix et la période d'origine.
        String snapshot = jdbc.sql("SELECT tariff_snapshot FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", id)
                .query(String.class)
                .single();
        assertThat(snapshot).contains("35000").contains("140000").doesNotContain("70000");
        // Et une nouvelle réservation, elle, suit le tarif d'aujourd'hui (plus de saison).
        assertThat(quote(10)).isEqualTo(200_000);
    }

    @Test
    void fPro23_publicListingShowsTheSeasonsAndTheNormalPrice() throws Exception {
        save(List.of(season(2, 4, 35_000))).andExpect(status().isOk());

        mvc.perform(get("/api/v1/public/listings/" + listing))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rental.pricePerDay").value(25_000))
                .andExpect(jsonPath("$.rental.seasons[0].pricePerDay").value(35_000))
                .andExpect(jsonPath("$.rental.seasons[0].startsOn")
                        .value(DAY.plusDays(2).toString()));
    }

    @Test
    void fPro23_aClientCannotChangeSeasons() throws Exception {
        Map<String, Object> rental = Map.of("pricePerDay", 25_000, "seasons", List.of(season(2, 4, 1)));
        mvc.perform(put("/api/v1/owner/listings/" + listing)
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("rental", rental))))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/v1/owner/listings/" + listing)
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("rental", rental))))
                .andExpect(status().isNotFound());
    }
}
