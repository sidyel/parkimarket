package sn.parkimarket.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.MutableClock;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-CLI-02 de bout en bout : connexion, jetons, déconnexion, mot de passe. */
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, SessionIT.TimeConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class SessionIT {

    private static final String PHONE = "+221771234567";
    private static final String PASSWORD = "Dakar2026";
    private static final String COOKIE = "pm_refresh";
    private static final String OWNER = "192.0.2.10";
    private static final String ATTACKER = "203.0.113.66";

    @TestConfiguration(proxyBeanMethods = false)
    static class TimeConfiguration {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.parse("2026-12-05T10:00:00Z"));
        }
    }

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private MutableClock clock;

    @Autowired
    private UserService users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    private User awa;

    @BeforeEach
    void oneAccount() {
        // Les compteurs de tentatives des tests précédents sont périmés.
        clock.advance(Duration.ofHours(1));
        jdbc.sql("DELETE FROM users").update();
        awa = users.create(
                new NewAccount("Awa", "Diop", PHONE, "awa@example.sn", passwordEncoder.encode(PASSWORD), true, false));
    }

    @Test
    void fCli02_logsInByPhoneAndSetsAProtectedCookie() throws Exception {
        login("+221 77 123 45 67", PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(jsonPath("$.user.firstName").value("Awa"))
                .andExpect(jsonPath("$.user.roles[0]").value("CLIENT"))
                .andExpect(cookie().httpOnly(COOKIE, true))
                .andExpect(cookie().secure(COOKIE, true))
                .andExpect(cookie().sameSite(COOKIE, "Strict"))
                .andExpect(cookie().path(COOKIE, "/api/v1/auth"))
                .andExpect(cookie().maxAge(COOKIE, 7 * 24 * 3600));
    }

    @Test
    void fCli02_logsInByEmailOnlyOnceTheAddressIsProven() throws Exception {
        login("awa@example.sn", PASSWORD).andExpect(status().isUnauthorized());

        jdbc.sql("UPDATE users SET email_verified = true").update();

        login("AWA@example.sn", PASSWORD).andExpect(status().isOk());
    }

    @Test
    void fCli02_answersTheSameForAWrongPasswordAndAnUnknownAccount() throws Exception {
        for (String identifier : new String[] {PHONE, "+221781111111", "inconnu@example.sn", "n'importe quoi"}) {
            login(identifier, "Mauvais2026")
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        }
    }

    @Test
    void fCli02_refusesASuspendedAccount() throws Exception {
        jdbc.sql("UPDATE users SET status = 'SUSPENDU'").update();

        login(PHONE, PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_SUSPENDED"));
    }

    @Test
    void sec02_signsTheAccessTokenWithRs256ForFifteenMinutes() throws Exception {
        String token = accessToken(loggedIn());

        String header = new String(java.util.Base64.getUrlDecoder().decode(token.split("\\.")[0]));
        assertThat(header).contains("\"alg\":\"RS256\"");
        me(token)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(awa.getId().toString()));

        clock.advance(Duration.ofMinutes(15).plusSeconds(1));

        me(token).andExpect(status().isUnauthorized());
    }

    @Test
    void sec03_refusesAMissingForgedOrForeignToken() throws Exception {
        String token = accessToken(loggedIn());
        mvc.perform(get("/api/v1/me")).andExpect(status().isUnauthorized());
        me(token.substring(0, token.length() - 4) + "AAAA").andExpect(status().isUnauthorized());

        var generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair = generator.generateKeyPair();
        var key = new com.nimbusds.jose.jwk.RSAKey.Builder((RSAPublicKey) pair.getPublic())
                .privateKey((RSAPrivateKey) pair.getPrivate())
                .build();
        var foreign = new NimbusJwtEncoder(
                new com.nimbusds.jose.jwk.source.ImmutableJWKSet<>(new com.nimbusds.jose.jwk.JWKSet(key)));
        me(sign(foreign, "parkimarket")).andExpect(status().isUnauthorized());
        me(sign(jwtEncoder, "quelqu-un-d-autre")).andExpect(status().isUnauthorized());
        me(sign(jwtEncoder, "parkimarket")).andExpect(status().isOk());
    }

    @Test
    void sec02_storesTheRefreshTokenHashed() throws Exception {
        Cookie refresh = refreshCookie(loggedIn());

        assertThat(jdbc.sql("SELECT token_hash FROM refresh_tokens")
                        .query(String.class)
                        .single())
                .hasSize(64)
                .isNotEqualTo(refresh.getValue());
    }

    @Test
    void sec02_rotatesTheRefreshTokenOnEveryUse() throws Exception {
        Cookie first = refreshCookie(loggedIn());

        MvcResult renewed = refresh(first).andExpect(status().isOk()).andReturn();
        Cookie second = refreshCookie(renewed);

        assertThat(second.getValue()).isNotEqualTo(first.getValue());
        me(accessToken(renewed)).andExpect(status().isOk());
        refresh(second).andExpect(status().isOk());
    }

    @Test
    void sec02_reusingAnOldRefreshTokenRevokesTheWholeConnection() throws Exception {
        Cookie first = refreshCookie(loggedIn());
        Cookie second = refreshCookie(refresh(first).andReturn());
        Cookie elsewhere = refreshCookie(loggedIn());

        refresh(first)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));

        refresh(second).andExpect(status().isUnauthorized());
        // Une connexion distincte n'est pas touchée.
        refresh(elsewhere).andExpect(status().isOk());
    }

    @Test
    void sec02_refreshTokensLastSevenDays() throws Exception {
        Cookie refresh = refreshCookie(loggedIn());

        clock.advance(Duration.ofDays(7));

        refresh(refresh).andExpect(status().isUnauthorized());
    }

    @Test
    void sec02_logoutRevokesTheRefreshTokenAndClearsTheCookie() throws Exception {
        Cookie refresh = refreshCookie(loggedIn());

        mvc.perform(post("/api/v1/auth/logout").cookie(refresh))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge(COOKIE, 0));

        refresh(refresh).andExpect(status().isUnauthorized());
    }

    @Test
    void sec02_refreshWithoutACookieIsRefused() throws Exception {
        mvc.perform(post("/api/v1/auth/refresh"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SESSION_EXPIRED"));
    }

    @Test
    void sec02_changingThePasswordRevokesEveryOtherConnection() throws Exception {
        Cookie elsewhere = refreshCookie(loggedIn());
        MvcResult here = loggedIn();

        MvcResult changed = changePassword(accessToken(here), PASSWORD, "Thies2027")
                .andExpect(status().isOk())
                .andReturn();

        refresh(elsewhere).andExpect(status().isUnauthorized());
        refresh(refreshCookie(here)).andExpect(status().isUnauthorized());
        login(PHONE, PASSWORD).andExpect(status().isUnauthorized());
        login(PHONE, "Thies2027").andExpect(status().isOk());
        assertThat(refreshCookie(changed).getValue()).isNotBlank();
    }

    @Test
    void sec01_refusesAWrongCurrentAWeakOrAnUnchangedPassword() throws Exception {
        String token = accessToken(loggedIn());

        changePassword(token, "Mauvais2026", "Thies2027")
                .andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));
        changePassword(token, PASSWORD, "court1").andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
        changePassword(token, PASSWORD, PASSWORD).andExpect(jsonPath("$.code").value("PASSWORD_UNCHANGED"));
    }

    @Test
    void sec04_allowsFiveFailuresPerFifteenMinutesPerPhoneAndAddress() throws Exception {
        jdbc.sql("UPDATE users SET email_verified = true").update();
        failures(5, ATTACKER);

        // Même le bon mot de passe, et même par l'adresse e-mail.
        login(PHONE, PASSWORD, ATTACKER)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("LOGIN_RATE_LIMITED"));
        login("awa@example.sn", PASSWORD, ATTACKER).andExpect(status().isTooManyRequests());
        // Le titulaire, depuis une autre adresse, n'est pas bloqué.
        login(PHONE, PASSWORD, OWNER).andExpect(status().isOk());
        login("+221781111111", "Mauvais2026", ATTACKER).andExpect(status().isUnauthorized());

        clock.advance(Duration.ofMinutes(15));

        login(PHONE, PASSWORD, ATTACKER).andExpect(status().isOk());
    }

    @Test
    void sec04_blocksTheAccountForEveryoneAfterTwentyFailuresInAnHour() throws Exception {
        for (int address = 1; address <= 3; address++) {
            failures(5, "198.51.100." + address);
        }
        // Les essais refusés par la limite d'une adresse ne comptent pas contre le compte.
        for (int i = 0; i < 10; i++) {
            login(PHONE, PASSWORD, "198.51.100.1").andExpect(status().isTooManyRequests());
        }
        failures(4, "198.51.100.4");
        login(PHONE, PASSWORD, OWNER).andExpect(status().isOk());
        failures(1, "198.51.100.5");

        login(PHONE, PASSWORD, OWNER).andExpect(status().isTooManyRequests());

        clock.advance(Duration.ofHours(1));

        login(PHONE, PASSWORD, OWNER).andExpect(status().isOk());
    }

    @Test
    void sec04_followsTheAccountThresholdFromTheSettings() throws Exception {
        setting("security.login.account_max_failures", "2");
        try {
            failures(2, ATTACKER);

            login(PHONE, PASSWORD, OWNER).andExpect(status().isTooManyRequests());
        } finally {
            setting("security.login.account_max_failures", "20");
        }
    }

    @Test
    void sec04_aSuccessfulLoginIsNotAFailure() throws Exception {
        for (int i = 0; i < 4; i++) {
            failures(4, OWNER);
            login(PHONE, PASSWORD, OWNER).andExpect(status().isOk());
        }
    }

    @Test
    void recordsWhoChangedTheAccount() throws Exception {
        changePassword(accessToken(loggedIn()), PASSWORD, "Thies2027").andExpect(status().isOk());

        assertThat(jdbc.sql("SELECT CAST(created_by AS text) FROM refresh_tokens ORDER BY created_at DESC, created_by")
                        .query(String.class)
                        .list())
                .contains(awa.getId().toString());
    }

    private void failures(int count, String address) throws Exception {
        for (int i = 0; i < count; i++) {
            login(PHONE, "Mauvais2026", address).andExpect(status().isUnauthorized());
        }
    }

    private void setting(String key, String value) {
        jdbc.sql("UPDATE settings SET value = :value WHERE key = :key")
                .param("value", value)
                .param("key", key)
                .update();
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return login(identifier, password, OWNER);
    }

    private ResultActions login(String identifier, String password, String address) throws Exception {
        return mvc.perform(post("/api/v1/auth/login")
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("identifier", identifier, "password", password))));
    }

    private MvcResult loggedIn() throws Exception {
        return login(PHONE, PASSWORD).andExpect(status().isOk()).andReturn();
    }

    private ResultActions refresh(Cookie refresh) throws Exception {
        return mvc.perform(post("/api/v1/auth/refresh").cookie(refresh));
    }

    private ResultActions me(String token) throws Exception {
        return mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
    }

    private ResultActions changePassword(String token, String current, String next) throws Exception {
        return mvc.perform(post("/api/v1/me/password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("currentPassword", current, "newPassword", next))));
    }

    private String accessToken(MvcResult result) throws Exception {
        JsonNode body = json.readTree(result.getResponse().getContentAsString());
        return body.get("accessToken").asString();
    }

    private static Cookie refreshCookie(MvcResult result) {
        return result.getResponse().getCookie(COOKIE);
    }

    private String sign(JwtEncoder encoder, String issuer) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(awa.getId().toString())
                .issuedAt(clock.instant())
                .expiresAt(clock.instant().plusSeconds(60))
                .build();
        return encoder.encode(JwtEncoderParameters.from(
                        JwsHeader.with(SignatureAlgorithm.RS256).build(), claims))
                .getTokenValue();
    }
}
