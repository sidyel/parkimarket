package sn.parkimarket.admin.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.admin.application.ImplementedFeatures;
import sn.parkimarket.admin.application.RequiresFeature;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** 9.7 et F-ADM-53 : activation des modules, fermeture côté API et journal d'audit. */
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, AdminFeatureIT.ClosedModules.class})
@SpringBootTest
@AutoConfigureMockMvc
class AdminFeatureIT {

    private static final String ADMIN = "+221771111111";
    private static final String CLIENT = "+221772222222";
    private static final String PASSWORD = "Dakar2026";

    /** Routes de test, fermées par un module comme le seront celles des lots suivants. */
    @RestController
    @RequestMapping("/api/v1/public/closed-module-test")
    static class ClosedModules {

        @GetMapping("/subscriptions")
        @RequiresFeature(Feature.SUBSCRIPTIONS)
        String subscriptions() {
            return "ouvert";
        }

        @GetMapping("/promotions")
        @RequiresFeature(Feature.PROMOTIONS)
        String promotions() {
            return "ouvert";
        }

        @GetMapping("/free")
        String free() {
            return "libre";
        }
    }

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

    /** Les modules des lots suivants sont déclarés construits, sauf dans le test dédié. */
    @MockitoBean
    private ImplementedFeatures implemented;

    private String adminToken;

    @BeforeEach
    void admin() throws Exception {
        when(implemented.isImplemented(any())).thenReturn(true);
        jdbc.sql("DELETE FROM audit_logs").update();
        jdbc.sql("DELETE FROM users").update();
        account(ADMIN, "ADMIN");
        account(CLIENT, "CLIENT");
        adminToken = token(ADMIN);
    }

    @AfterEach
    void launchState() {
        setting("subscriptions", "false");
        setting("promotions", "false");
        setting("tenders", "false");
        setting("imports", "false");
        setting("payment.secure", "true");
        setting("payment.direct", "true");
    }

    @Test
    void sec03_isReservedToAdministrators() throws Exception {
        mvc.perform(get("/api/v1/admin/features")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/v1/admin/features")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(state(true))))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/admin/features").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isForbidden());
        update(token(CLIENT), state(true)).andExpect(status().isForbidden());
        assertThat(flag("subscriptions")).isEqualTo("false");

        mvc.perform(get("/api/v1/admin/features").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paymentSecure").value(true))
                .andExpect(jsonPath("$.subscriptions").value(false));
    }

    @Test
    void sec03_aSuperAdministratorHasTheAdministratorRights() throws Exception {
        jdbc.sql("UPDATE user_roles SET role = 'SUPER_ADMIN' WHERE user_id = (SELECT id FROM users WHERE phone = :p)")
                .param("p", ADMIN)
                .update();

        update(token(ADMIN), state(true)).andExpect(status().isOk());
    }

    @Test
    void feature_aChangeAppliesAtOnceDespiteTheCache() throws Exception {
        mvc.perform(get("/api/v1/public/features"))
                .andExpect(jsonPath("$.subscriptions").value(false));

        update(adminToken, state(true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.subscriptions").value(true))
                .andExpect(jsonPath("$.imports").value(true));

        mvc.perform(get("/api/v1/public/features"))
                .andExpect(jsonPath("$.subscriptions").value(true))
                .andExpect(jsonPath("$.tenders").value(true));
        update(adminToken, state(false, true, false)).andExpect(status().isOk());
        mvc.perform(get("/api/v1/public/features"))
                .andExpect(jsonPath("$.subscriptions").value(false));
    }

    @Test
    void feature_closesTheApiOfADisabledModule() throws Exception {
        mvc.perform(get("/api/v1/public/closed-module-test/subscriptions"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FEATURE_DISABLED"));
        mvc.perform(get("/api/v1/public/closed-module-test/free")).andExpect(status().isOk());

        Map<String, Boolean> subscriptionsOnly = state(false, true, true);
        subscriptionsOnly.put("subscriptions", true);
        update(adminToken, subscriptionsOnly).andExpect(status().isOk());

        mvc.perform(get("/api/v1/public/closed-module-test/subscriptions")).andExpect(status().isOk());
        mvc.perform(get("/api/v1/public/closed-module-test/promotions"))
                .andExpect(jsonPath("$.code").value("FEATURE_DISABLED"));

        subscriptionsOnly.put("subscriptions", false);
        update(adminToken, subscriptionsOnly).andExpect(status().isOk());
        mvc.perform(get("/api/v1/public/closed-module-test/subscriptions")).andExpect(status().isNotFound());
    }

    @Test
    void feature_alwaysKeepsOnePaymentModeActive() throws Exception {
        update(adminToken, state(false, false, false))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_MODE_REQUIRED"));
        assertThat(flag("payment.secure")).isEqualTo("true");
        assertThat(flag("payment.direct")).isEqualTo("true");
        assertThat(auditCount()).isZero();

        update(adminToken, state(false, true, false)).andExpect(status().isOk());
        update(adminToken, state(false, false, true)).andExpect(status().isOk());
        update(adminToken, state(false, false, false)).andExpect(status().isConflict());
        assertThat(flag("payment.secure")).isEqualTo("false");
        assertThat(flag("payment.direct")).isEqualTo("true");
    }

    @Test
    void feature_refusesToEnableAModuleThatIsNotBuiltYet() throws Exception {
        when(implemented.isImplemented(Feature.TENDERS)).thenReturn(false);

        mvc.perform(get("/api/v1/admin/features").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(jsonPath("$.availableFromLot.tenders").value(7))
                .andExpect(jsonPath("$.availableFromLot.imports").doesNotExist());

        update(adminToken, state(true))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FEATURE_NOT_IMPLEMENTED"));
        assertThat(flag("tenders")).isEqualTo("false");
        assertThat(flag("imports")).isEqualTo("false");
        assertThat(auditCount()).isZero();

        Map<String, Boolean> others = state(true);
        others.put("tenders", false);
        update(adminToken, others).andExpect(status().isOk());
        assertThat(flag("imports")).isEqualTo("true");
    }

    @Test
    void feature_stillLetsAnAdministratorSwitchAModuleOff() throws Exception {
        setting("tenders", "true");
        when(implemented.isImplemented(Feature.TENDERS)).thenReturn(false);

        update(adminToken, state(false)).andExpect(status().isOk());

        assertThat(flag("tenders")).isEqualTo("false");
    }

    @Test
    void feature_refusesAnIncompleteState() throws Exception {
        Map<String, Boolean> partial = state(false);
        partial.remove("paymentDirect");

        update(adminToken, partial).andExpect(status().isBadRequest());

        assertThat(flag("payment.direct")).isEqualTo("true");
    }

    @Test
    void fAdm53_recordsWhoChangedWhatAndWhen() throws Exception {
        update(adminToken, state(true, true, false)).andExpect(status().isOk());

        Map<String, Object> entry = jdbc.sql("""
                        SELECT a.action, a.entity_type, a.ip, CAST(a.before AS text) AS before,
                               CAST(a.after AS text) AS after, u.phone
                        FROM audit_logs a JOIN users u ON u.id = a.actor_id
                        """).query().singleRow();
        assertThat(entry.get("action")).isEqualTo("FEATURES_UPDATED");
        assertThat(entry.get("entity_type")).isEqualTo("FEATURES");
        assertThat(entry.get("phone")).isEqualTo(ADMIN);
        assertThat(entry.get("ip")).isEqualTo("127.0.0.1");
        // Seuls les modules modifiés figurent dans le journal.
        assertThat(json.readTree((String) entry.get("before")).propertyNames())
                .containsExactlyInAnyOrder(
                        "feature.subscriptions.enabled",
                        "feature.promotions.enabled",
                        "feature.tenders.enabled",
                        "feature.imports.enabled",
                        "feature.payment.direct.enabled");
        assertThat(json.readTree((String) entry.get("after"))
                        .get("feature.payment.direct.enabled")
                        .asBoolean())
                .isFalse();
        assertThat(json.readTree((String) entry.get("before"))
                        .get("feature.payment.direct.enabled")
                        .asBoolean())
                .isTrue();
    }

    @Test
    void fAdm53_writesNothingWhenNothingChanges() throws Exception {
        update(adminToken, state(false, true, true)).andExpect(status().isOk());

        assertThat(auditCount()).isZero();
    }

    @Test
    void sec10_keepsTheJournalOutOfReachOfTheApi() throws Exception {
        mvc.perform(post("/api/v1/admin/audit-logs").header(HttpHeaders.AUTHORIZATION, adminToken))
                .andExpect(status().is4xxClientError());
    }

    /** Les quatre modules optionnels à {@code optional}, les deux paiements à {@code payments}. */
    private static Map<String, Boolean> state(boolean optional, boolean secure, boolean direct) {
        Map<String, Boolean> state = new LinkedHashMap<>();
        state.put("subscriptions", optional);
        state.put("promotions", optional);
        state.put("tenders", optional);
        state.put("imports", optional);
        state.put("paymentSecure", secure);
        state.put("paymentDirect", direct);
        return state;
    }

    private static Map<String, Boolean> state(boolean optional) {
        return state(optional, true, true);
    }

    private ResultActions update(String token, Map<String, Boolean> body) throws Exception {
        return mvc.perform(put("/api/v1/admin/features")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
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

    private String flag(String name) {
        return jdbc.sql("SELECT value FROM settings WHERE key = :key")
                .param("key", "feature." + name + ".enabled")
                .query(String.class)
                .single();
    }

    private void setting(String name, String value) {
        jdbc.sql("UPDATE settings SET value = :value WHERE key = :key")
                .param("value", value)
                .param("key", "feature." + name + ".enabled")
                .update();
    }

    private long auditCount() {
        return jdbc.sql("SELECT count(*) FROM audit_logs").query(Long.class).single();
    }
}
