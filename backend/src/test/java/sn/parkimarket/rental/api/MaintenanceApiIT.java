package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.rental.application.ReservationService.NewReservation;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-PRO-15, F-CLI-20, SEC-03 : maintenance d'un véhicule et calendrier public d'une annonce. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MaintenanceApiIT {

    private static final String OWNER = "+221775600001";
    private static final String OTHER = "+221775600002";
    private static final String CLIENT = "+221775600003";
    private static final String PASSWORD = "Dakar2026";
    private static final LocalDate DAY = LocalDate.now(BusinessTime.ZONE).plusDays(30);

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private UserService users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ReservationService reservations;

    private String ownerToken;
    private String otherToken;
    private UUID vehicle;
    private UUID listing;

    @BeforeEach
    void data() throws Exception {
        reset();
        account(OWNER, "OWNER");
        account(OTHER, "OWNER");
        account(CLIENT, "CLIENT");
        SearchData.establishment(jdbc, "Dakar", "parc-entretien", true);
        SearchData.listing(
                jdbc,
                "parc-entretien",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40_000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        jdbc.sql("UPDATE parkings SET owner_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("phone", OWNER)
                .update();
        vehicle = jdbc.sql("SELECT vehicle_id FROM listings").query(UUID.class).single();
        listing = jdbc.sql("SELECT id FROM listings").query(UUID.class).single();
        ownerToken = token(OWNER);
        otherToken = token(OTHER);
    }

    @AfterEach
    void reset() {
        jdbc.sql("DELETE FROM reservations").update();
        jdbc.sql("DELETE FROM maintenance_periods").update();
        SearchData.clear(jdbc);
    }

    @Test
    void sec03_aMaintenanceBelongsToTheOwnerOfTheVehicle() throws Exception {
        String url = "/api/v1/owner/vehicles/" + vehicle + "/maintenance";
        mvc.perform(get(url)).andExpect(status().isUnauthorized());
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, token(CLIENT))).andExpect(status().isForbidden());
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, otherToken)).andExpect(status().isNotFound());
        create(otherToken, url, 3, 8, 3, 18).andExpect(status().isNotFound());

        create(ownerToken, url, 3, 8, 3, 18).andExpect(status().isCreated());
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, otherToken)).andExpect(status().isNotFound());
        assertThat(jdbc.sql("SELECT count(*) FROM maintenance_periods")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void f_pro15_createsUpdatesListsAndDeletesAPeriodInDakarTime() throws Exception {
        String url = "/api/v1/owner/vehicles/" + vehicle + "/maintenance";

        String created = create(ownerToken, url, 3, 8, 3, 18)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.start").value(DAY.plusDays(3) + "T08:00:00Z"))
                .andExpect(jsonPath("$.reason").value("Vidange"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = json.readTree(created).get("id").asString();

        mvc.perform(put(url + "/" + id)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(3, 9, 4, 12, "Pneus")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reason").value("Pneus"))
                .andExpect(jsonPath("$.end").value(DAY.plusDays(4) + "T12:00:00Z"));
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(jsonPath("$.length()").value(1));

        mvc.perform(delete(url + "/" + id).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isNoContent());
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(delete(url + "/" + id).header(HttpHeaders.AUTHORIZATION, ownerToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void f_pro15_refusesOverlapsAndInvalidPeriods() throws Exception {
        String url = "/api/v1/owner/vehicles/" + vehicle + "/maintenance";
        create(ownerToken, url, 3, 8, 3, 18).andExpect(status().isCreated());

        create(ownerToken, url, 3, 12, 3, 20)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MAINTENANCE_OVERLAP"));
        create(ownerToken, url, 5, 18, 5, 8).andExpect(status().isBadRequest());
        create(ownerToken, url, -40, 8, -39, 8).andExpect(status().isBadRequest());
        mvc.perform(post(url)
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void f_cli20_thePublicCalendarShowsBlockedPeriodsWithTheirMarginAndNothingElse() throws Exception {
        String url = "/api/v1/owner/vehicles/" + vehicle + "/maintenance";
        create(ownerToken, url, 3, 8, 3, 18).andExpect(status().isCreated());
        jdbc.sql("UPDATE users SET birth_date = '1990-01-01', license_date = '2015-01-01' WHERE phone = :p")
                .param("p", CLIENT)
                .update();
        UUID client = jdbc.sql("SELECT id FROM users WHERE phone = :p")
                .param("p", CLIENT)
                .query(UUID.class)
                .single();
        reservations.create(new NewReservation(
                client, listing, DAY.atTime(8, 0), DAY.atTime(12, 0), false, List.of(), PaymentMode.ESPECES));

        String window = "?from=" + DAY.minusDays(1) + "T00:00:00&to=" + DAY.plusDays(10) + "T00:00:00";
        mvc.perform(get("/api/v1/public/listings/" + listing + "/availability" + window))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unavailable.length()").value(2))
                // 8 h à 12 h plus 2 h de marge de préparation.
                .andExpect(jsonPath("$.unavailable[0].start").value(DAY + "T08:00:00Z"))
                .andExpect(jsonPath("$.unavailable[0].end").value(DAY + "T14:00:00Z"))
                .andExpect(jsonPath("$.unavailable[1].start").value(DAY.plusDays(3) + "T08:00:00Z"))
                .andExpect(jsonPath("$.unavailable[0].reference").doesNotExist());

        mvc.perform(get("/api/v1/public/listings/" + listing + "/availability?from=" + DAY.plusDays(6) + "T00:00:00&to="
                        + DAY.plusDays(8) + "T00:00:00"))
                .andExpect(jsonPath("$.unavailable.length()").value(0));
    }

    @Test
    void f_cli20_refusesABadWindowAndAnInvisibleListing() throws Exception {
        String base = "/api/v1/public/listings/" + listing + "/availability";
        mvc.perform(get(base + "?from=" + DAY + "T00:00:00&to=" + DAY.minusDays(1) + "T00:00:00"))
                .andExpect(status().isBadRequest());
        mvc.perform(get(base + "?from=" + DAY + "T00:00:00&to=" + DAY.plusDays(500) + "T00:00:00"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/public/listings/" + UUID.randomUUID() + "/availability?from=" + DAY + "T00:00:00&to="
                        + DAY.plusDays(1) + "T00:00:00"))
                .andExpect(status().isNotFound());
        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU'").update();
        mvc.perform(get(base + "?from=" + DAY + "T00:00:00&to=" + DAY.plusDays(1) + "T00:00:00"))
                .andExpect(status().isNotFound());
    }

    private ResultActions create(String token, String url, int fromDay, int fromHour, int toDay, int toHour)
            throws Exception {
        return mvc.perform(post(url)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(fromDay, fromHour, toDay, toHour, "Vidange")));
    }

    private String body(int fromDay, int fromHour, int toDay, int toHour, String reason) {
        LocalDateTime start = DAY.plusDays(fromDay).atTime(fromHour, 0);
        LocalDateTime end = DAY.plusDays(toDay).atTime(toHour, 0);
        return json.writeValueAsString(Map.of("start", start.toString(), "end", end.toString(), "reason", reason));
    }

    private void account(String phone, String role) {
        users.create(new NewAccount("Awa", "Diop", phone, null, passwordEncoder.encode(PASSWORD), true, false));
        jdbc.sql("UPDATE user_roles SET role = :role WHERE user_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("role", role)
                .param("phone", phone)
                .update();
    }

    private String token(String phone) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", phone, "password", PASSWORD))))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }
}
