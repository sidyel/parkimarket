package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.time.BusinessTime;

/** F-PRO-65 : véhicules les plus loués, revenus par véhicule, annulations, note, vues des annonces. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class OwnerStatsIT extends MoneyIT {

    private static final String MANAGER = "+221775920041";
    private static final String BROWSER =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/126 Mobile Safari/537.36";

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM parking_managers").update();
        jdbc.sql("DELETE FROM listing_view_days").update();
    }

    private ResultActions stats(String phone, String query) throws Exception {
        return mvc.perform(get("/api/v1/owner/parkings/" + parking + "/stats" + query)
                .header(HttpHeaders.AUTHORIZATION, token(phone)));
    }

    private ResultActions dashboard(String phone) throws Exception {
        return mvc.perform(get("/api/v1/owner/parkings/" + parking + "/dashboard")
                .header(HttpHeaders.AUTHORIZATION, token(phone)));
    }

    private UUID firstVehicle() {
        return jdbc.sql("SELECT id FROM vehicles ORDER BY created_at LIMIT 1")
                .query(UUID.class)
                .single();
    }

    /** Un second véhicule de l'établissement, créé par l'import CSV (6.7). */
    private UUID secondVehicle() throws Exception {
        String file = "Marque;Modèle;Immatriculation\nToyota;Hiace;DK-7777-AB\n";
        mvc.perform(multipart("/api/v1/owner/parkings/" + parking + "/vehicles/import")
                        .file(new MockMultipartFile("file", "v.csv", "text/csv", file.getBytes(StandardCharsets.UTF_8)))
                        .param("preview", "false")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk());
        return jdbc.sql("SELECT id FROM vehicles WHERE plate_number = 'DK7777AB'")
                .query(UUID.class)
                .single();
    }

    /** Place la réservation dans le mois en cours, sur ce véhicule, un jour donné du mois (08 h, un jour). */
    private void settle(String reservation, UUID vehicle, int dayOfMonth, String status) {
        LocalDate day = LocalDate.now(BusinessTime.ZONE).withDayOfMonth(dayOfMonth);
        jdbc.sql("UPDATE reservations SET vehicle_id = :vehicle, status = :status,"
                        + " start_at = CAST(:s AS timestamptz), end_at = CAST(:e AS timestamptz)"
                        + " WHERE id = CAST(:id AS uuid)")
                .param("vehicle", vehicle)
                .param("status", status)
                .param("s", day + "T08:00:00Z")
                .param("e", day.plusDays(1) + "T08:00:00Z")
                .param("id", reservation)
                .update();
    }

    private ResultActions view(String agent, String token) throws Exception {
        var request = post("/api/v1/public/listings/" + listing + "/view");
        if (agent != null) {
            request.header(HttpHeaders.USER_AGENT, agent);
        }
        if (token != null) {
            request.header(HttpHeaders.AUTHORIZATION, token);
        }
        return mvc.perform(request);
    }

    private long views() {
        return count("SELECT coalesce(sum(views), 0) FROM listing_view_days");
    }

    @Test
    void fPro65_theRevenueIsTheDashboardRevenueSplitPerVehicle() throws Exception {
        UUID other = secondVehicle();
        String online = paid(0); // 75 000 en ligne
        String cash = reserve("ESPECES", 10);
        cash(token(OWNER), cash, 70_000).andExpect(status().isOk());
        settle(online, firstVehicle(), 3, "TERMINEE");
        settle(cash, other, 6, "TERMINEE");

        long revenue = 145_000;
        dashboard(OWNER).andExpect(jsonPath("$.revenue").value(revenue));
        stats(OWNER, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenue").value(revenue))
                .andExpect(jsonPath("$.revenueAfterCommission").value(dashboardAfterCommission()))
                .andExpect(jsonPath("$.vehicles.length()").value(2))
                .andExpect(
                        jsonPath("$.vehicles[?(@.plate == 'DK7777AB')].revenue").value(70_000))
                .andExpect(jsonPath("$.vehicles[?(@.vehicleId == '" + firstVehicle() + "')].revenue")
                        .value(75_000));
    }

    private long dashboardAfterCommission() throws Exception {
        String body = dashboard(OWNER).andReturn().getResponse().getContentAsString();
        return json.readTree(body).get("revenueAfterCommission").asLong();
    }

    @Test
    void fPro65_theMostRentedVehicleComesFirstAndTheCancellationRateIsCancelledOverAll() throws Exception {
        UUID other = secondVehicle();
        settle(reserve("ESPECES", 0), firstVehicle(), 3, "TERMINEE");
        settle(reserve("ESPECES", 10), firstVehicle(), 6, "TERMINEE");
        settle(reserve("ESPECES", 20), other, 9, "CONFIRMEE");
        settle(reserve("ESPECES", 40), other, 12, "ANNULEE_CLIENT");

        stats(OWNER, "")
                .andExpect(jsonPath("$.rentals").value(3))
                .andExpect(jsonPath("$.cancellations").value(1))
                // 1 annulée sur 4 demandes : 25 %.
                .andExpect(jsonPath("$.cancellationPercent").value(25))
                .andExpect(
                        jsonPath("$.vehicles[0].vehicleId").value(firstVehicle().toString()))
                .andExpect(jsonPath("$.vehicles[0].rentals").value(2))
                .andExpect(jsonPath("$.vehicles[1].rentals").value(1))
                .andExpect(jsonPath("$.vehicles[1].cancellations").value(1));
    }

    @Test
    void fPro65_thePeriodLimitsWhatIsCounted() throws Exception {
        settle(reserve("ESPECES", 0), firstVehicle(), 3, "TERMINEE");
        LocalDate month = LocalDate.now(BusinessTime.ZONE).withDayOfMonth(1);
        stats(OWNER, "?from=" + month + "&to=" + month.plusDays(1))
                .andExpect(jsonPath("$.rentals").value(0));
        stats(OWNER, "?from=" + month.plusDays(2) + "&to=" + month.plusDays(3))
                .andExpect(jsonPath("$.rentals").value(1));
        stats(OWNER, "?from=" + month.plusDays(5) + "&to=" + month).andExpect(status().isBadRequest());
        stats(OWNER, "?from=" + month + "&to=" + month.plusDays(700)).andExpect(status().isBadRequest());
    }

    @Test
    void fPro65_aManagerSeesTheStatisticsWithoutAnyRevenue() throws Exception {
        settle(paid(0), firstVehicle(), 3, "TERMINEE");
        account(MANAGER, "MANAGER");
        jdbc.sql("INSERT INTO parking_managers (parking_id, phone, user_id, active, invitation_expires_at)"
                        + " VALUES (:parking, :phone, :user, true, now())")
                .param("parking", parking)
                .param("phone", MANAGER)
                .param("user", id(MANAGER))
                .update();

        stats(MANAGER, "")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rentals").value(1))
                .andExpect(jsonPath("$.vehicles[0].rentals").value(1))
                .andExpect(jsonPath("$.revenue").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.revenueAfterCommission").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.vehicles[0].revenue").doesNotHaveJsonPath());
        // Le propriétaire, lui, les voit.
        stats(OWNER, "").andExpect(jsonPath("$.revenue").value(75_000));
    }

    @Test
    void sec03_anotherEstablishmentCannotReadTheStatistics() throws Exception {
        stats(OTHER_OWNER, "").andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/stats")).andExpect(status().isUnauthorized());
    }

    @Test
    void fPro65_aViewIsCountedPerListingAndPerDayWithoutAnyPersonalData() throws Exception {
        view(BROWSER, null).andExpect(status().isNoContent());
        view(BROWSER, token(CLIENT)).andExpect(status().isNoContent());

        assertThat(views()).isEqualTo(2);
        // Un seul compteur par annonce et par jour : la table ne garde ni adresse, ni agent, ni personne.
        assertThat(count("SELECT count(*) FROM listing_view_days")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM information_schema.columns WHERE table_name = 'listing_view_days'"))
                .isEqualTo(3);
        LocalDate today = LocalDate.now(BusinessTime.ZONE);
        stats(OWNER, "?from=" + today + "&to=" + today)
                .andExpect(jsonPath("$.totalViews").value(2))
                .andExpect(jsonPath("$.listings[0].views").value(2))
                .andExpect(jsonPath("$.viewsPerDay[0].views").value(2))
                .andExpect(jsonPath("$.viewsPerDay[0].day").value(today.toString()));
        stats(OWNER, "?from=" + today.plusDays(1) + "&to=" + today.plusDays(2))
                .andExpect(jsonPath("$.totalViews").value(0));
    }

    @Test
    void fPro65_knownBotsAndVisitsWithoutAnAgentAreNotCounted() throws Exception {
        view("Mozilla/5.0 (compatible; Googlebot/2.1; +http://www.google.com/bot.html)", null);
        view("facebookexternalhit/1.1", null);
        view("Mozilla/5.0 AppleWebKit/537.36 (KHTML, like Gecko; compatible; bingbot/2.0)", null);
        view(null, null).andExpect(status().isNoContent());
        view("", null).andExpect(status().isNoContent());
        assertThat(views()).isZero();

        // La liste des robots est un réglage : l'administrateur peut en ajouter.
        view("SuperAudit/3.0", null);
        assertThat(views()).isEqualTo(1);
        jdbc.sql("UPDATE settings SET value = '[\"bot\",\"superaudit\"]' WHERE key = 'stats.bot_user_agents'")
                .update();
        view("SuperAudit/3.0", null);
        assertThat(views()).isEqualTo(1);
        jdbc.sql("UPDATE settings SET value = (SELECT '[\"bot\",\"crawl\",\"spider\",\"slurp\",\"facebookexternalhit\","
                        + "\"facebot\",\"whatsapp\",\"telegram\",\"preview\",\"headless\",\"lighthouse\",\"curl\","
                        + "\"wget\",\"python-requests\",\"okhttp\",\"go-http-client\",\"monitor\",\"uptime\"]')"
                        + " WHERE key = 'stats.bot_user_agents'")
                .update();
    }

    @Test
    void fPro65_theEstablishmentTeamIsNotCounted() throws Exception {
        account(MANAGER, "MANAGER");
        jdbc.sql("INSERT INTO parking_managers (parking_id, phone, user_id, active, invitation_expires_at)"
                        + " VALUES (:parking, :phone, :user, true, now())")
                .param("parking", parking)
                .param("phone", MANAGER)
                .param("user", id(MANAGER))
                .update();

        view(BROWSER, token(OWNER)).andExpect(status().isNoContent());
        view(BROWSER, token(MANAGER)).andExpect(status().isNoContent());
        assertThat(views()).isZero();
        // Le propriétaire d'un autre établissement est un visiteur comme un autre.
        view(BROWSER, token(OTHER_OWNER)).andExpect(status().isNoContent());
        assertThat(views()).isEqualTo(1);
    }

    @Test
    void fPro65_aHiddenListingGetsNoViews() throws Exception {
        jdbc.sql("UPDATE listings SET status = 'SUSPENDUE'").update();
        view(BROWSER, null).andExpect(status().isNoContent());
        assertThat(views()).isZero();
    }
}
