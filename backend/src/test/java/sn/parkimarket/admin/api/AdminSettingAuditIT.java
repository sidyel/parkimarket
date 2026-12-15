package sn.parkimarket.admin.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.LinkedHashMap;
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
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-ADM-50 et F-ADM-53 : paramètres généraux et consultation du journal d'audit. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AdminSettingAuditIT {

    private static final String ADMIN = "+221774400001";
    private static final String CLIENT = "+221774400002";
    private static final String PASSWORD = "Dakar2026";
    private static final String SETTINGS = "/api/v1/admin/settings";
    private static final String AUDIT = "/api/v1/admin/audit-logs";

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
    private SettingService settings;

    private String adminToken;

    @BeforeEach
    void data() throws Exception {
        jdbc.sql("DELETE FROM audit_logs").update();
        jdbc.sql("DELETE FROM users").update();
        account(ADMIN, "ADMIN");
        account(CLIENT, "CLIENT");
        adminToken = token(ADMIN);
    }

    @AfterEach
    void restore() {
        jdbc.sql("UPDATE settings SET value = '20' WHERE key = 'search.page_size'")
                .update();
        jdbc.sql("UPDATE settings SET value = '8' WHERE key = 'home.featured_count'")
                .update();
        jdbc.sql("UPDATE settings SET value = '' WHERE key = 'support.email'").update();
    }

    @Test
    void sec03_onlyAnAdministratorReadsAndChangesSettingsAndTheJournal() throws Exception {
        mvc.perform(get(SETTINGS)).andExpect(status().isUnauthorized());
        mvc.perform(get(SETTINGS).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isForbidden());
        update(token(CLIENT), Map.of("search.page_size", "30")).andExpect(status().isForbidden());
        mvc.perform(get(AUDIT)).andExpect(status().isUnauthorized());
        mvc.perform(get(AUDIT).header(HttpHeaders.AUTHORIZATION, token(CLIENT))).andExpect(status().isForbidden());
        assertThat(settings.getInt("search.page_size")).isEqualTo(20);
    }

    @Test
    void f_adm50_listsTheSettingsExceptThoseWithTheirOwnScreen() throws Exception {
        String body = mvc.perform(get(SETTINGS).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(body).contains("search.page_size", "security.requests.max_per_minute", "support.email");
        assertThat(body).doesNotContain("feature.").doesNotContain("seo.");
    }

    @Test
    void f_adm50_aChangeAppliesAtOnceAndIsJournaled() throws Exception {
        Map<String, String> change = new LinkedHashMap<>();
        change.put("search.page_size", "30");
        change.put("support.email", "aide@parkimarket.sn");

        update(adminToken, change).andExpect(status().isOk());

        assertThat(settings.getInt("search.page_size")).isEqualTo(30);
        assertThat(settings.getText("support.email")).contains("aide@parkimarket.sn");
        mvc.perform(get(AUDIT + "?action=SETTING_UPDATED").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].actorName").value("Awa Diop"))
                .andExpect(jsonPath("$.items[0].before.value").exists())
                .andExpect(jsonPath("$.items[0].after.key").exists());
    }

    @Test
    void f_adm50_aRefusedValueChangesNothing() throws Exception {
        Map<String, String> change = new LinkedHashMap<>();
        change.put("search.page_size", "30");
        change.put("home.featured_count", "beaucoup");

        update(adminToken, change).andExpect(status().isBadRequest());
        update(adminToken, Map.of("search.page_size", "-3")).andExpect(status().isBadRequest());
        update(adminToken, Map.of("search.page_size", "2.5")).andExpect(status().isBadRequest());
        update(adminToken, Map.of("inconnu.cle", "1")).andExpect(status().isBadRequest());
        update(adminToken, Map.of("feature.payment.secure.enabled", "false")).andExpect(status().isBadRequest());
        update(adminToken, Map.of("seo.site_name", "X")).andExpect(status().isBadRequest());

        assertThat(settings.getInt("search.page_size")).isEqualTo(20);
        assertThat(settings.getInt("home.featured_count")).isEqualTo(8);
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs").query(Long.class).single())
                .isZero();
    }

    @Test
    void f_adm53_filtersByWhoWhatAndPeriodWithPages() throws Exception {
        update(adminToken, Map.of("search.page_size", "30")).andExpect(status().isOk());
        update(adminToken, Map.of("home.featured_count", "6")).andExpect(status().isOk());
        update(adminToken, Map.of("support.email", "a@b.sn")).andExpect(status().isOk());
        UUID admin = jdbc.sql("SELECT id FROM users WHERE phone = :p")
                .param("p", ADMIN)
                .query(UUID.class)
                .single();
        jdbc.sql("""
                INSERT INTO audit_logs (actor_id, action, entity_type, ip, created_at)
                VALUES (NULL, 'AUTRE_ACTION', 'AUTRE', '127.0.0.1', now() - interval '3 days')
                """).update();

        // Qui.
        mvc.perform(get(AUDIT + "?actorId=" + admin).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(3));
        mvc.perform(get(AUDIT + "?actorId=" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(0));
        // Quoi.
        mvc.perform(get(AUDIT + "?action=autre").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].actorName").doesNotExist());
        mvc.perform(get(AUDIT + "?entityType=SETTING").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(3));
        mvc.perform(get(AUDIT + "?action=100%").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(0));
        // Quand.
        String recent = Instant.now().minusSeconds(3_600).toString();
        mvc.perform(get(AUDIT + "?from=" + recent).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(3));
        mvc.perform(get(AUDIT + "?to=" + recent).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(1));
        mvc.perform(get(AUDIT + "?from=" + Instant.now().plusSeconds(60)).header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.total").value(0));
        // Pages : du plus récent au plus ancien.
        mvc.perform(get(AUDIT + "?size=3&page=1").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.items.length()").value(3))
                .andExpect(jsonPath("$.total").value(4))
                .andExpect(jsonPath("$.items[2].action").value("SETTING_UPDATED"));
        mvc.perform(get(AUDIT + "?size=3&page=2").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].action").value("AUTRE_ACTION"));
    }

    @Test
    void f_adm53_refusesAnInvalidPageOrPeriod() throws Exception {
        mvc.perform(get(AUDIT + "?page=0").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isBadRequest());
        mvc.perform(get(AUDIT + "?size=201").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isBadRequest());
        mvc.perform(get(AUDIT + "?size=0").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isBadRequest());
        mvc.perform(get(AUDIT + "?from=2026-12-02T00:00:00Z&to=2026-12-01T00:00:00Z")
                        .header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isBadRequest());
    }

    private ResultActions update(String token, Map<String, String> values) throws Exception {
        return mvc.perform(put(SETTINGS)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(values)));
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
