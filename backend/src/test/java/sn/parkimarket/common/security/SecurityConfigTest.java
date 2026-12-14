package sn.parkimarket.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.FeatureService;
import sn.parkimarket.common.security.AccountStates.AccountState;

// Avant le contexte, pour capturer ce qu'il écrit au démarrage.
@ExtendWith(OutputCaptureExtension.class)
@WebMvcTest(controllers = SecurityConfigTest.ProbeController.class)
@Import({SecurityConfig.class, SecurityConfigTest.ProbeController.class})
@TestPropertySource(properties = "app.cors.allowed-origins=http://localhost:4200")
class SecurityConfigTest {

    private static final UUID CLIENT_ID = UUID.fromString("6f1c1f4e-1d2a-4c55-9d0a-2f4a1d2b3c4d");
    private static final UUID SUPER_ID = UUID.fromString("7a2d2e5f-2e3b-4d66-8e1b-3a5b2e3c4d5e");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    // Requis par l'intercepteur qui ferme les modules désactivés (9.7).
    @MockitoBean
    private FeatureService features;

    @MockitoBean
    private AccountStates accounts;

    @Test
    void sec04_warnsAtStartupWhenTheRateLimiterIsOff(CapturedOutput output) {
        // Ce contexte réduit n'a pas de limiteur : même situation qu'avec app.rate-limit.enabled=false.
        assertThat(output).contains("Limitation de débit désactivée");
    }

    @Test
    void sec03_publicRoutesAreOpen() throws Exception {
        mvc.perform(get("/api/v1/public/probe")).andExpect(status().isOk());
    }

    @Test
    void sec03_otherRoutesAreClosedWithAProblemDetail() throws Exception {
        mvc.perform(get("/api/v1/me/probe"))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    @WithMockUser(roles = "CLIENT")
    void sec03_missingRoleIsForbidden() throws Exception {
        mvc.perform(get("/api/v1/admin/probe"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void sec03_rolesComeFromTheDatabaseNotTheTokenAndASuperAdminIsAnAdmin() throws Exception {
        // Le jeton prétend le contraire de la base : c'est la base qui compte.
        when(jwtDecoder.decode("client")).thenReturn(token("client", CLIENT_ID, "ADMIN"));
        when(jwtDecoder.decode("super")).thenReturn(token("super", SUPER_ID, "CLIENT"));
        when(accounts.find(CLIENT_ID)).thenReturn(Optional.of(new AccountState(true, Set.of("CLIENT"))));
        when(accounts.find(SUPER_ID)).thenReturn(Optional.of(new AccountState(true, Set.of("SUPER_ADMIN"))));

        mvc.perform(get("/api/v1/admin/probe").header(HttpHeaders.AUTHORIZATION, "Bearer client"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/admin/probe").header(HttpHeaders.AUTHORIZATION, "Bearer super"))
                .andExpect(status().isOk());
    }

    @Test
    void fAdm10_aSuspendedOrUnknownAccountIsRejectedEvenWithAValidToken() throws Exception {
        when(jwtDecoder.decode("suspended")).thenReturn(token("suspended", CLIENT_ID, "CLIENT"));
        when(jwtDecoder.decode("unknown")).thenReturn(token("unknown", SUPER_ID, "CLIENT"));
        when(accounts.find(CLIENT_ID)).thenReturn(Optional.of(new AccountState(false, Set.of("CLIENT"))));

        for (String value : List.of("suspended", "unknown")) {
            mvc.perform(get("/api/v1/me/probe").header(HttpHeaders.AUTHORIZATION, "Bearer " + value))
                    .andExpect(status().isUnauthorized());
        }
    }

    private static Jwt token(String value, UUID subject, String role) {
        return Jwt.withTokenValue(value)
                .header("alg", "RS256")
                .subject(subject.toString())
                .claim(TokenClaims.ROLES, List.of(role))
                .build();
    }

    @Test
    void sec08_corsAcceptsTheFrontendOrigin() throws Exception {
        mvc.perform(options("/api/v1/public/probe")
                        .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"));
    }

    @Test
    void sec08_corsRejectsAnyOtherOrigin() throws Exception {
        mvc.perform(options("/api/v1/public/probe")
                        .header(HttpHeaders.ORIGIN, "https://example.org")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden());
    }

    @RestController
    static class ProbeController {

        @GetMapping({"/api/v1/public/probe", "/api/v1/me/probe"})
        String probe() {
            return "ok";
        }

        @GetMapping("/api/v1/admin/probe")
        @PreAuthorize("hasRole('ADMIN')")
        String adminProbe() {
            return "ok";
        }
    }
}
