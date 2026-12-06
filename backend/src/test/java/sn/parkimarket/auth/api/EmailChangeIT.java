package sn.parkimarket.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.AsyncWork;
import sn.parkimarket.MutableClock;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.notification.application.EmailSender;
import sn.parkimarket.notification.application.SmsSender;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-CLI-04 : l'adresse e-mail ne change qu'une fois la nouvelle prouvée par un code. */
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, EmailChangeIT.TimeConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class EmailChangeIT {

    private static final String PHONE = "+221771234567";
    private static final String PASSWORD = "Dakar2026";
    private static final String OLD = "awa@example.sn";
    private static final String NEW = "awa.diop@example.sn";
    private static final Pattern CODE = Pattern.compile("\\b([0-9]{6})\\b");

    @TestConfiguration(proxyBeanMethods = false)
    static class TimeConfiguration {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.parse("2026-12-06T10:00:00Z"));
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

    @MockitoBean
    private EmailSender email;

    @MockitoBean
    private SmsSender sms;

    private String token;

    @Autowired
    private ThreadPoolTaskExecutor applicationTaskExecutor;

    @AfterEach
    void settleAsyncSends() throws InterruptedException {
        AsyncWork.awaitIdle(applicationTaskExecutor);
    }

    @BeforeEach
    void signedIn() throws Exception {
        clock.advance(Duration.ofHours(2));
        jdbc.sql("DELETE FROM otp_codes").update();
        jdbc.sql("DELETE FROM users").update();
        account(PHONE, OLD, false);
        token = signIn(PHONE).andReturn().getResponse().getContentAsString();
        token = "Bearer " + json.readTree(token).get("accessToken").asString();
    }

    @Test
    void fCli04_appliesTheNewAddressOnlyOnceProven() throws Exception {
        change(NEW, PASSWORD)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.expiresAt").exists());
        me().andExpect(jsonPath("$.email").value(OLD));

        confirm(lastCode(NEW))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(NEW))
                .andExpect(jsonPath("$.emailVerified").value(true));

        signIn(NEW).andExpect(status().isOk());
        verify(email, never()).send(eq(OLD), anyString(), anyString());
    }

    @Test
    void sec10_warnsTheOldProvenAddressOfTheChange() throws Exception {
        jdbc.sql("UPDATE users SET email_verified = true").update();

        change(NEW, PASSWORD);
        confirm(lastCode(NEW)).andExpect(status().isOk());

        verify(email, timeout(5000))
                .send(
                        eq(OLD),
                        eq("Alerte de sécurité ParkiMarket"),
                        contains("adresse e-mail ParkiMarket vient d'être modifiée"));
        verify(sms, after(500).never()).send(anyString(), anyString());
    }

    @Test
    void sec10_warnsBySmsWhenTheOldAddressWasNeverProven() throws Exception {
        change(NEW, PASSWORD);
        confirm(lastCode(NEW)).andExpect(status().isOk());

        verify(sms, timeout(5000)).send(eq(PHONE), contains("adresse e-mail ParkiMarket vient d'être modifiée"));
        verify(email, after(500).never()).send(eq(OLD), anyString(), anyString());
    }

    @Test
    void sec10_sendsNoAlertBeforeTheCodeIsConfirmed() throws Exception {
        jdbc.sql("UPDATE users SET email_verified = true").update();

        change(NEW, PASSWORD).andExpect(status().isAccepted());

        verify(email, after(500).never()).send(eq(OLD), anyString(), anyString());
        verify(sms, never()).send(anyString(), anyString());
    }

    @Test
    void fCli04_provesTheAddressGivenAtRegistration() throws Exception {
        change(OLD, PASSWORD).andExpect(status().isAccepted());
        confirm(lastCode(OLD)).andExpect(jsonPath("$.emailVerified").value(true));

        change(OLD, PASSWORD).andExpect(jsonPath("$.code").value("EMAIL_UNCHANGED"));
    }

    @Test
    void fCli04_asksForThePasswordAgain() throws Exception {
        change(NEW, "Mauvais2026").andExpect(jsonPath("$.code").value("CURRENT_PASSWORD_INVALID"));

        verify(email, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void sec04_limitsTheGuessingOfThePassword() throws Exception {
        for (int i = 0; i < 5; i++) {
            change(NEW, "Mauvais2026");
        }

        change(NEW, PASSWORD).andExpect(jsonPath("$.code").value("LOGIN_RATE_LIMITED"));
    }

    @Test
    void fCli04_neverRevealsThatTheAddressBelongsToSomeoneElse() throws Exception {
        account("+221781111111", NEW, true);

        change(NEW, PASSWORD)
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.expiresAt").exists());

        verify(email).send(eq(NEW), anyString(), contains("Vous avez déjà un compte"));
        confirm("000000").andExpect(jsonPath("$.code").value("OTP_INVALID"));
        me().andExpect(jsonPath("$.email").value(OLD));
    }

    @Test
    void sec05_aNewRequestCancelsThePreviousCode() throws Exception {
        change(NEW, PASSWORD);
        String first = lastCode(NEW);
        change("autre@example.sn", PASSWORD);
        String second = lastCode("autre@example.sn");

        if (!first.equals(second)) {
            confirm(first).andExpect(jsonPath("$.code").value("OTP_INVALID"));
        }
        confirm(second).andExpect(jsonPath("$.email").value("autre@example.sn"));
        confirm(second).andExpect(jsonPath("$.code").value("OTP_INVALID"));
    }

    @Test
    void sec04_sendsAtMostThreeCodesAnHourToAnAddress() throws Exception {
        for (int i = 0; i < 3; i++) {
            change(NEW, PASSWORD).andExpect(status().isAccepted());
        }

        change(NEW, PASSWORD).andExpect(jsonPath("$.code").value("OTP_RATE_LIMITED"));
        // La demande refusée n'a pas annulé le code en cours.
        confirm(lastCode(NEW)).andExpect(status().isOk());
    }

    @Test
    void sec03_requiresASignedInAccount() throws Exception {
        mvc.perform(post("/api/v1/me/email/confirm")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"code\":\"123456\"}"))
                .andExpect(status().isUnauthorized());
        assertThat(jdbc.sql("SELECT count(*) FROM email_changes")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    private void account(String phone, String address, boolean emailVerified) {
        users.create(
                new NewAccount("Awa", "Diop", phone, address, passwordEncoder.encode(PASSWORD), true, emailVerified));
    }

    private ResultActions signIn(String identifier) throws Exception {
        return send("/api/v1/auth/login", Map.of("identifier", identifier, "password", PASSWORD), null);
    }

    private ResultActions change(String address, String password) throws Exception {
        return send("/api/v1/me/email", Map.of("email", address, "currentPassword", password), token);
    }

    private ResultActions confirm(String code) throws Exception {
        return send("/api/v1/me/email/confirm", Map.of("code", code), token);
    }

    private ResultActions me() throws Exception {
        return mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions send(String path, Object body, String authorization) throws Exception {
        var request = post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        if (authorization != null) {
            request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return mvc.perform(request);
    }

    private String lastCode(String address) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(email, atLeastOnce()).send(eq(address), anyString(), body.capture());
        Matcher matcher = CODE.matcher(body.getValue());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
