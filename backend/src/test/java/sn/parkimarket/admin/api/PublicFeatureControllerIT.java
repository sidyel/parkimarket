package sn.parkimarket.admin.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import sn.parkimarket.TestcontainersConfiguration;

@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "app.features.cache-ttl=0s")
@AutoConfigureMockMvc
class PublicFeatureControllerIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Test
    void returnsTheLaunchStateWithoutAuthentication() throws Exception {
        mvc.perform(get("/api/v1/public/features"))
                .andExpect(status().isOk())
                .andExpect(content().json("""
                                {"subscriptions": false, "promotions": false, "tenders": false,
                                 "imports": false, "paymentSecure": true, "paymentDirect": true}
                                """, org.springframework.test.json.JsonCompareMode.STRICT));
    }

    @Test
    void reflectsAChangeMadeInTheSettingsWithoutRestart() throws Exception {
        setFlag("feature.tenders.enabled", "true");
        try {
            mvc.perform(get("/api/v1/public/features"))
                    .andExpect(jsonPath("$.tenders").value(true));
        } finally {
            setFlag("feature.tenders.enabled", "false");
        }
    }

    @Test
    void exposesHealthAndTheApiDocumentation() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/public/features'].get.operationId")
                        .value("getFeatures"));
    }

    @Test
    void servesSwaggerUiOnItsShortAddress() throws Exception {
        mvc.perform(get("/swagger-ui")).andExpect(redirectedUrl("/swagger-ui.html"));
    }

    @Test
    void sec03_keepsOtherActuatorEndpointsClosed() throws Exception {
        mvc.perform(get("/actuator/env")).andExpect(status().isUnauthorized());
    }

    private void setFlag(String key, String value) {
        jdbc.sql("UPDATE settings SET value = ? WHERE key = ?")
                .params(value, key)
                .update();
    }
}
