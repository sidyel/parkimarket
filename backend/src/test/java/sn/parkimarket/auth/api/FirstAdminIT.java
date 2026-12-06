package sn.parkimarket.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.auth.application.FirstAdminInitializer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Premier administrateur : créé depuis l'environnement, mot de passe à changer, jamais journalisé. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {"app.admin.phone=+221 77 000 00 00", "app.admin.password=" + FirstAdminIT.INITIAL})
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
class FirstAdminIT {

    static final String INITIAL = "Provisoire-Secret-2026";
    private static final String CHOSEN = "Choisi-Secret-2027";
    private static final String PHONE = "+221770000000";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private FirstAdminInitializer initializer;

    @Autowired
    private ApplicationArguments arguments;

    @Test
    void createsOneSuperAdminWhoMustChangeTheirPasswordWithoutEverLoggingIt(CapturedOutput output) throws Exception {
        jdbc.sql("DELETE FROM users").update();
        initializer.run(arguments);
        initializer.run(arguments);
        assertThat(jdbc.sql("SELECT count(*) FROM user_roles WHERE role = 'SUPER_ADMIN'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);

        JsonNode session = body(login(INITIAL)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(true)));
        String token = session.get("accessToken").asString();

        // Rien d'autre que lire son compte et changer le mot de passe.
        withToken(get("/api/v1/me"), token).andExpect(status().isOk());
        withToken(get("/api/v1/admin/features"), token)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("PASSWORD_CHANGE_REQUIRED"));

        JsonNode renewed = body(withToken(
                        post("/api/v1/me/password")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(
                                        Map.of("currentPassword", INITIAL, "newPassword", CHOSEN))),
                        token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.mustChangePassword").value(false)));

        // Une fois le mot de passe choisi, le super-administrateur accède à l'espace admin (9.7).
        withToken(get("/api/v1/admin/features"), renewed.get("accessToken").asString())
                .andExpect(status().isOk());
        login(INITIAL).andExpect(status().isUnauthorized());
        assertThat(output.getAll()).contains("Premier administrateur créé").doesNotContain(INITIAL, CHOSEN);
    }

    private ResultActions login(String password) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("identifier", PHONE, "password", password))));
    }

    private ResultActions withToken(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token)
            throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }
}
