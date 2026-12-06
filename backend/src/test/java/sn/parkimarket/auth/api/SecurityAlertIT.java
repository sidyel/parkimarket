package sn.parkimarket.auth.api;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.AsyncWork;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.notification.application.EmailSender;
import sn.parkimarket.notification.application.SmsSender;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** Alerte envoyée au titulaire quand son mot de passe change (F-CLI-04, SEC-10). */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SecurityAlertIT {

    private static final String PHONE = "+221771234567";
    private static final String EMAIL = "awa@example.sn";
    private static final String PASSWORD = "Dakar2026";
    private static final String NEW = "Thies2027";
    private static final int WAIT = 5000;
    private static final int SILENCE = 500;
    private static final String ALERT = "mot de passe ParkiMarket vient d'être modifié";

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

    @MockitoBean
    private SmsSender sms;

    @MockitoBean
    private EmailSender email;

    @Autowired
    private ThreadPoolTaskExecutor applicationTaskExecutor;

    @AfterEach
    void settleAsyncSends() throws InterruptedException {
        AsyncWork.awaitIdle(applicationTaskExecutor);
    }

    @BeforeEach
    void cleanSlate() {
        jdbc.sql("DELETE FROM users").update();
    }

    @Test
    void sec10_alertsTheProvenEmailWhenThePasswordChanges() throws Exception {
        account(PHONE, EMAIL, true, true);

        changePassword(PHONE).andExpect(status().isOk());

        verify(email, timeout(WAIT)).send(eq(EMAIL), eq("Alerte de sécurité ParkiMarket"), contains(ALERT));
        verify(sms, after(SILENCE).never()).send(anyString(), anyString());
    }

    @Test
    void sec10_fallsBackToSmsWithoutAProvenEmail() throws Exception {
        account(PHONE, null, true, false);

        changePassword(PHONE).andExpect(status().isOk());

        verify(sms, timeout(WAIT)).send(eq(PHONE), contains(ALERT));
        verify(email, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void sec10_neverWritesToAnUnprovenEmail() throws Exception {
        account(PHONE, EMAIL, true, false);

        changePassword(PHONE).andExpect(status().isOk());

        verify(sms, timeout(WAIT)).send(eq(PHONE), contains(ALERT));
        verify(email, after(SILENCE).never()).send(eq(EMAIL), anyString(), anyString());
    }

    @Test
    void sec10_usesTheEmailWhenTheCountryHasNoSms() throws Exception {
        account("+33612345678", EMAIL, true, true);

        changePassword("+33612345678").andExpect(status().isOk());

        verify(email, timeout(WAIT)).send(eq(EMAIL), anyString(), contains(ALERT));
        verify(sms, after(SILENCE).never()).send(anyString(), anyString());
    }

    @Test
    void sec10_sendsNothingWhenThePasswordWasWrong() throws Exception {
        account(PHONE, EMAIL, true, true);

        send("/api/v1/me/password", Map.of("currentPassword", "Mauvais2026", "newPassword", NEW), token(PHONE))
                .andExpect(status().isBadRequest());

        verify(email, after(SILENCE).never()).send(anyString(), anyString(), anyString());
        verify(sms, never()).send(anyString(), anyString());
    }

    @Test
    void sec10_aFailedSendDoesNotUndoTheChange() throws Exception {
        account(PHONE, EMAIL, true, true);
        doThrow(new IllegalStateException("panne")).when(email).send(anyString(), anyString(), anyString());

        changePassword(PHONE).andExpect(status().isOk());

        send("/api/v1/auth/login", Map.of("identifier", PHONE, "password", NEW), null)
                .andExpect(status().isOk());
    }

    private void account(String phone, String address, boolean phoneVerified, boolean emailVerified) {
        users.create(new NewAccount(
                "Awa", "Diop", phone, address, passwordEncoder.encode(PASSWORD), phoneVerified, emailVerified));
    }

    private ResultActions changePassword(String phone) throws Exception {
        return send("/api/v1/me/password", Map.of("currentPassword", PASSWORD, "newPassword", NEW), token(phone));
    }

    private String token(String phone) throws Exception {
        String body = send("/api/v1/auth/login", Map.of("identifier", phone, "password", PASSWORD), null)
                .andReturn()
                .getResponse()
                .getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }

    private ResultActions send(String path, Object body, String authorization) throws Exception {
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body));
        if (authorization != null) {
            request.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return mvc.perform(request);
    }
}
