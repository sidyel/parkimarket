package sn.parkimarket.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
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
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-ADM-10 : recherche, fiche, suspension, réactivation, réinitialisation. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AdminUserIT {

    private static final String ADMIN = "+221771111111";
    private static final String CLIENT = "+221772222222";
    private static final String OTHER_ADMIN = "+221773333333";
    private static final String PASSWORD = "Dakar2026";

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

    private UUID adminId;
    private UUID clientId;
    private String admin;

    /** Ce qu'une connexion rend : le jeton d'accès et le cookie de renouvellement. */
    private record SignedIn(String bearer, Cookie refresh) {}

    @BeforeEach
    void accounts() throws Exception {
        jdbc.sql("DELETE FROM audit_logs").update();
        jdbc.sql("DELETE FROM otp_codes").update();
        jdbc.sql("DELETE FROM users").update();
        adminId = account("Awa", "Diop", ADMIN, "ADMIN");
        clientId = account("Moussa", "Ndiaye", CLIENT, "CLIENT");
        admin = signIn(ADMIN).bearer();
    }

    @Test
    void fAdm10_findsAccountsByNameOrNumber() throws Exception {
        search("moussa nd", null).andExpect(jsonPath("$.content.length()").value(1));
        search("77 222 22 22", null).andExpect(jsonPath("$.content[0].phone").value(CLIENT));
        search("", null).andExpect(jsonPath("$.totalElements").value(2));
        search("%", null).andExpect(jsonPath("$.totalElements").value(0));
        search("", "SUSPENDU").andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void fAdm10_suspensionCutsAccessAtOnceAndReactivationRestoresIt() throws Exception {
        SignedIn client = signIn(CLIENT);
        me(client.bearer()).andExpect(status().isOk());

        suspend(clientId, "Faux documents").andExpect(status().isNoContent());

        // Le même jeton d'accès, encore valable 15 minutes, ne vaut plus rien.
        me(client.bearer()).andExpect(status().isUnauthorized());
        renew(client.refresh()).andExpect(status().isUnauthorized());
        attempt(CLIENT)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
        suspend(clientId, "Encore").andExpect(status().isConflict());
        search("", "SUSPENDU").andExpect(jsonPath("$.totalElements").value(1));

        action(clientId, "reactivate").andExpect(status().isNoContent());

        attempt(CLIENT).andExpect(status().isOk());
        // Les jetons de renouvellement fermés le restent.
        renew(client.refresh()).andExpect(status().isUnauthorized());

        mvc.perform(get("/api/v1/admin/users/" + clientId).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.account.status").value("ACTIF"))
                .andExpect(jsonPath("$.history[0].action").value("USER_REACTIVATED"))
                .andExpect(jsonPath("$.history[1].action").value("USER_SUSPENDED"))
                .andExpect(jsonPath("$.history[1].reason").value("Faux documents"))
                .andExpect(jsonPath("$.history[1].actorName").value("Awa Diop"));
    }

    /** Section 2 : un rôle donné ou retiré s'applique au jeton déjà émis. */
    @Test
    void sec03_aRoleChangeAppliesToTheTokenAlreadyIssued() throws Exception {
        String client = signIn(CLIENT).bearer();
        searchAs(client).andExpect(status().isForbidden());

        role(clientId, "ADMIN");
        searchAs(client).andExpect(status().isOk());

        role(clientId, "CLIENT");
        searchAs(client).andExpect(status().isForbidden());
    }

    @Test
    void fAdm10_nobodyActsOnThemselvesAndOnlyASuperAdminActsOnAnAdmin() throws Exception {
        UUID other = account("Fatou", "Sarr", OTHER_ADMIN, "ADMIN");

        suspend(adminId, "Essai")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SELF_ACTION"));
        suspend(other, "Essai").andExpect(status().isForbidden());
        suspend(clientId, " ").andExpect(status().isBadRequest());

        role(adminId, "SUPER_ADMIN");
        suspend(other, "Essai").andExpect(status().isNoContent());
    }

    @Test
    void fAdm10_sendsAResetCodeWithoutEverSeeingAPassword() throws Exception {
        action(clientId, "password-reset").andExpect(status().isAccepted());

        assertThat(jdbc.sql("SELECT count(*) FROM otp_codes WHERE purpose = 'MOT_DE_PASSE'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT action FROM audit_logs").query(String.class).list())
                .contains("USER_PASSWORD_RESET_SENT");
        suspend(clientId, "Essai");
        action(clientId, "password-reset").andExpect(status().isConflict());
    }

    private UUID account(String first, String last, String phone, String role) {
        UUID id = users.create(new NewAccount(first, last, phone, null, passwordEncoder.encode(PASSWORD), true, false))
                .getId();
        role(id, role);
        return id;
    }

    private void role(UUID id, String role) {
        jdbc.sql("UPDATE user_roles SET role = :role WHERE user_id = :id")
                .param("role", role)
                .param("id", id)
                .update();
    }

    private ResultActions attempt(String phone) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("identifier", phone, "password", PASSWORD))));
    }

    private SignedIn signIn(String phone) throws Exception {
        var response = attempt(phone).andExpect(status().isOk()).andReturn().getResponse();
        String token =
                json.readTree(response.getContentAsString()).get("accessToken").asString();
        return new SignedIn("Bearer " + token, response.getCookies()[0]);
    }

    private ResultActions renew(Cookie refresh) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").cookie(refresh));
    }

    private ResultActions me(String token) throws Exception {
        return mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions search(String q, String filter) throws Exception {
        var request = get("/api/v1/admin/users").param("q", q).header(HttpHeaders.AUTHORIZATION, admin);
        if (filter != null) {
            request.param("status", filter);
        }
        return mvc.perform(request).andExpect(status().isOk());
    }

    private ResultActions searchAs(String token) throws Exception {
        return mvc.perform(get("/api/v1/admin/users").header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions suspend(UUID id, String reason) throws Exception {
        return mvc.perform(post("/api/v1/admin/users/" + id + "/suspend")
                .header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("reason", reason))));
    }

    private ResultActions action(UUID id, String action) throws Exception {
        return mvc.perform(post("/api/v1/admin/users/" + id + "/" + action).header(HttpHeaders.AUTHORIZATION, admin));
    }
}
