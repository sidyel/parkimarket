package sn.parkimarket.finance.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.finance.application.CommissionRateService;
import sn.parkimarket.finance.application.CommissionRateService.Applied;
import sn.parkimarket.finance.domain.CommissionType;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-ADM-31, F-ADM-53 et section 8.2 : taux de commission, historique, jamais dans le code. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CommissionRateIT {

    private static final String ADMIN = "+221773300001";
    private static final String CLIENT = "+221773300002";
    private static final String PASSWORD = "Dakar2026";
    private static final String API = "/api/v1/admin/commission-rates";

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
    private CommissionRateService rates;

    private String adminToken;
    private UUID parkingId;

    @BeforeEach
    void data() throws Exception {
        reset();
        account(ADMIN, "ADMIN");
        account(CLIENT, "CLIENT");
        adminToken = token(ADMIN);
        SearchData.establishment(jdbc, "Dakar", "parc-taux", true);
        parkingId = jdbc.sql("SELECT id FROM parkings WHERE slug = 'parc-taux'")
                .query(UUID.class)
                .single();
    }

    @AfterEach
    void reset() {
        jdbc.sql("DELETE FROM commission_rates").update();
        SearchData.clear(jdbc);
        jdbc.sql("DELETE FROM audit_logs").update();
        jdbc.sql("""
                INSERT INTO commission_rates (transaction_type, rate_bp, cap, valid_from) VALUES
                    ('LOCATION', 1000, NULL, '2000-01-01T00:00:00Z'),
                    ('PLACE', 1000, NULL, '2000-01-01T00:00:00Z'),
                    ('VENTE', 300, 500000, '2000-01-01T00:00:00Z'),
                    ('SERVICE_FEE', 0, NULL, '2000-01-01T00:00:00Z'),
                    ('IMPORT', 500, NULL, '2000-01-01T00:00:00Z')
                """).update();
    }

    @Test
    void sec8_2_launchRatesComeFromTheDatabase() {
        assertThat(rates.resolve(CommissionType.LOCATION, null).rateBp()).isEqualTo(1_000);
        assertThat(rates.resolve(CommissionType.PLACE, null).rateBp()).isEqualTo(1_000);
        Applied sale = rates.resolve(CommissionType.VENTE, null);
        assertThat(sale.rateBp()).isEqualTo(300);
        assertThat(sale.cap()).isEqualTo(500_000);
        assertThat(rates.resolve(CommissionType.SERVICE_FEE, null).rateBp()).isZero();
        assertThat(rates.resolve(CommissionType.IMPORT, null).rateBp()).isEqualTo(500);
    }

    @Test
    void sec03_onlyAnAdministratorManagesRates() throws Exception {
        mvc.perform(get(API)).andExpect(status().isUnauthorized());
        mvc.perform(get(API).header(HttpHeaders.AUTHORIZATION, token(CLIENT))).andExpect(status().isForbidden());
        create(token(CLIENT), body("LOCATION", null, 1_200, null, null)).andExpect(status().isForbidden());
        assertThat(rates.resolve(CommissionType.LOCATION, null).rateBp()).isEqualTo(1_000);

        mvc.perform(get(API).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(5));
    }

    @Test
    void f_adm31_aNewRateAppliesAtOnceAndTheHistoryKeepsTheOldOne() throws Exception {
        Instant before = Instant.now();

        create(adminToken, body("LOCATION", null, 1_200, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.rateBp").value(1_200))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        assertThat(rates.resolve(CommissionType.LOCATION, null).rateBp()).isEqualTo(1_200);
        // L'ancien taux reste lisible à sa date.
        assertThat(rates.rateAt(CommissionType.LOCATION, null, before.minusSeconds(60))
                        .rateBp())
                .isEqualTo(1_000);
        mvc.perform(get(API + "?type=LOCATION&history=true").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"))
                .andExpect(jsonPath("$[1].status").value("ENDED"))
                .andExpect(jsonPath("$[1].rateBp").value(1_000));
        mvc.perform(get(API + "?type=LOCATION").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.length()").value(1));
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs WHERE action = 'COMMISSION_RATE_CREATED'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void f_adm31_aFutureEffectiveDateKeepsTheCurrentRateUntilThen() throws Exception {
        Instant later = Instant.now().plus(Duration.ofHours(2));

        create(adminToken, body("LOCATION", null, 1_500, null, later))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("SCHEDULED"));

        assertThat(rates.resolve(CommissionType.LOCATION, null).rateBp()).isEqualTo(1_000);
        assertThat(rates.rateAt(CommissionType.LOCATION, null, later.plusSeconds(1))
                        .rateBp())
                .isEqualTo(1_500);
        assertThat(rates.rateAt(CommissionType.LOCATION, null, later.minusSeconds(1))
                        .rateBp())
                .isEqualTo(1_000);
    }

    @Test
    void f_adm31_aNewScheduledRateReplacesTheOneNotYetInForce() throws Exception {
        Instant first = Instant.now().plus(Duration.ofHours(2));
        Instant second = Instant.now().plus(Duration.ofHours(4));
        create(adminToken, body("LOCATION", null, 1_500, null, first)).andExpect(status().isCreated());

        create(adminToken, body("LOCATION", null, 1_800, null, second)).andExpect(status().isCreated());

        mvc.perform(get(API + "?type=LOCATION").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.length()").value(2));
        assertThat(rates.rateAt(CommissionType.LOCATION, null, first.plusSeconds(1))
                        .rateBp())
                .isEqualTo(1_000);
        assertThat(rates.rateAt(CommissionType.LOCATION, null, second.plusSeconds(1))
                        .rateBp())
                .isEqualTo(1_800);
    }

    @Test
    void f_adm31_aRateForOneEstablishmentOverridesTheDefaultUntilItIsEnded() throws Exception {
        String id = id(create(adminToken, body("LOCATION", parkingId, 700, null, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parkingName").value("parc-taux")));

        assertThat(rates.resolve(CommissionType.LOCATION, parkingId).rateBp()).isEqualTo(700);
        assertThat(rates.resolve(CommissionType.LOCATION, null).rateBp()).isEqualTo(1_000);
        assertThat(rates.resolve(CommissionType.VENTE, parkingId).rateBp()).isEqualTo(300);

        mvc.perform(delete(API + "/" + id).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNoContent());
        assertThat(rates.resolve(CommissionType.LOCATION, parkingId).rateBp()).isEqualTo(1_000);
    }

    @Test
    void f_adm31_refusesInvalidRates() throws Exception {
        Instant past = Instant.now().minusSeconds(3_600);

        create(adminToken, body("LOCATION", null, 10_001, null, null)).andExpect(status().isBadRequest());
        create(adminToken, body("LOCATION", null, -1, null, null)).andExpect(status().isBadRequest());
        create(adminToken, body("VENTE", null, 300, 0L, null)).andExpect(status().isBadRequest());
        create(adminToken, body("VENTE", null, 300, -5L, null)).andExpect(status().isBadRequest());
        create(adminToken, body("LOCATION", null, 1_000, 100_000L, null)).andExpect(status().isBadRequest());
        create(adminToken, body("LOCATION", null, 1_200, null, past)).andExpect(status().isBadRequest());
        create(adminToken, body("LOCATION", UUID.randomUUID(), 1_200, null, null))
                .andExpect(status().isNotFound());

        assertThat(rates.resolve(CommissionType.LOCATION, null).rateBp()).isEqualTo(1_000);
        assertThat(jdbc.sql("SELECT count(*) FROM commission_rates")
                        .query(Long.class)
                        .single())
                .isEqualTo(5);

        // Les bornes sont acceptées : 0 % et 100 %, plafond positif sur la vente.
        create(adminToken, body("SERVICE_FEE", null, 10_000, null, null)).andExpect(status().isCreated());
        create(adminToken, body("SERVICE_FEE", null, 0, null, null)).andExpect(status().isCreated());
        create(adminToken, body("VENTE", null, 250, 400_000L, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cap").value(400_000));
    }

    @Test
    void f_adm31_theDefaultRateAndThePastCannotBeRemovedButAScheduledRateCan() throws Exception {
        String defaultId = jdbc.sql("SELECT id::text FROM commission_rates WHERE transaction_type = 'LOCATION'")
                .query(String.class)
                .single();
        mvc.perform(delete(API + "/" + defaultId).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RATE_NOT_REMOVABLE"));
        mvc.perform(delete(API + "/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNotFound());

        Instant later = Instant.now().plus(Duration.ofHours(2));
        String scheduled = id(create(adminToken, body("LOCATION", null, 1_500, null, later)));
        mvc.perform(delete(API + "/" + scheduled).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isNoContent());

        // Le taux précédent reprend sans trou.
        assertThat(rates.rateAt(CommissionType.LOCATION, null, later.plusSeconds(1))
                        .rateBp())
                .isEqualTo(1_000);
        assertThat(jdbc.sql(
                                "SELECT count(*) FROM commission_rates WHERE transaction_type = 'LOCATION' AND valid_to IS NOT NULL")
                        .query(Long.class)
                        .single())
                .isZero();

        // Un taux terminé reste dans l'historique.
        create(adminToken, body("LOCATION", null, 1_200, null, null)).andExpect(status().isCreated());
        String ended = jdbc.sql(
                        "SELECT id::text FROM commission_rates WHERE rate_bp = 1000 AND transaction_type = 'LOCATION'")
                .query(String.class)
                .single();
        mvc.perform(delete(API + "/" + ended).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isConflict());
    }

    @Test
    void sec8_2_theDatabaseRefusesOverlappingRates() {
        assertThatThrownBy(() -> jdbc.sql("""
                                INSERT INTO commission_rates (transaction_type, rate_bp, valid_from)
                                VALUES ('LOCATION', 900, now())
                                """).update()).isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("""
                                INSERT INTO commission_rates (transaction_type, rate_bp, valid_from)
                                VALUES ('LOCATION', 10001, '1999-01-01T00:00:00Z')
                                """).update()).isInstanceOf(DataAccessException.class);
    }

    @Test
    void sec8_2_aRateChangeNeverModifiesWhatWasAlreadyApplied() throws Exception {
        // Une transaction copie le taux à sa création.
        Applied copiedByATransaction = rates.resolve(CommissionType.LOCATION, null);
        Instant atCreation = Instant.now();

        create(adminToken, body("LOCATION", null, 1_800, null, null)).andExpect(status().isCreated());

        assertThat(copiedByATransaction.rateBp()).isEqualTo(1_000);
        assertThat(rates.rateAt(CommissionType.LOCATION, null, atCreation).rateBp())
                .isEqualTo(1_000);
        // La ligne de l'ancien taux n'a changé que par sa fin.
        Map<String, Object> old = jdbc.sql("SELECT rate_bp, cap, valid_from FROM commission_rates WHERE id = :id")
                .param("id", copiedByATransaction.id())
                .query()
                .singleRow();
        assertThat(old.get("rate_bp")).isEqualTo(1_000);
        // La base refuse de modifier un taux existant, même en SQL direct.
        assertThatThrownBy(() -> jdbc.sql("UPDATE commission_rates SET rate_bp = 1 WHERE id = :id")
                        .param("id", copiedByATransaction.id())
                        .update())
                .isInstanceOf(DataAccessException.class);
        assertThatThrownBy(() -> jdbc.sql("UPDATE commission_rates SET valid_from = now() WHERE id = :id")
                        .param("id", copiedByATransaction.id())
                        .update())
                .isInstanceOf(DataAccessException.class);
        assertThat(jdbc.sql("SELECT rate_bp FROM commission_rates WHERE id = :id")
                        .param("id", copiedByATransaction.id())
                        .query(Integer.class)
                        .single())
                .isEqualTo(1_000);
    }

    private ResultActions create(String token, Map<String, Object> body) throws Exception {
        return mvc.perform(post(API)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private static Map<String, Object> body(String type, UUID parking, int rateBp, Long cap, Instant effectiveFrom) {
        Map<String, Object> body = new HashMap<>();
        body.put("transactionType", type);
        body.put("parkingId", parking);
        body.put("rateBp", rateBp);
        body.put("cap", cap);
        body.put("effectiveFrom", effectiveFrom == null ? null : effectiveFrom.toString());
        return body;
    }

    private String id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString())
                .get("id")
                .asString();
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
