package sn.parkimarket.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import jakarta.servlet.http.Cookie;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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

/** F-CLI-03 de bout en bout. Les envois partent après la réponse : les tests les attendent. */
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, PasswordResetIT.TimeConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class PasswordResetIT {

    private static final String PHONE = "+221771234567";
    private static final String UNKNOWN = "+221781111111";
    private static final String EMAIL = "awa@example.sn";
    private static final String OLD = "Dakar2026";
    private static final String NEW = "Thies2027";
    private static final Pattern CODE = Pattern.compile("\\b([0-9]{6})\\b");
    private static final int WAIT = 5000;
    private static final int SILENCE = 500;
    private static final String ATTACKER = "203.0.113.66";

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
        clock.advance(Duration.ofHours(2));
        jdbc.sql("DELETE FROM otp_codes").update();
        jdbc.sql("DELETE FROM users").update();
    }

    @Test
    void fCli03_resetsThePasswordWithTheSmsCode() throws Exception {
        account(PHONE, null, true, false);
        Cookie elsewhere = login(PHONE, OLD)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getCookie("pm_refresh");

        forgot("+221 77 123 45 67")
                .andExpect(status().isAccepted())
                .andExpect(content().string(""));
        reset(PHONE, smsCode(PHONE, 1), NEW).andExpect(status().isNoContent());

        login(PHONE, OLD).andExpect(status().isUnauthorized());
        login(PHONE, NEW).andExpect(status().isOk());
        // SEC-02 : les connexions ouvertes avant tombent.
        mvc.perform(post("/api/v1/auth/refresh").cookie(elsewhere)).andExpect(status().isUnauthorized());
        verify(email, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void sec10_alertsTheProvenEmailOnceThePasswordIsReset() throws Exception {
        account(PHONE, EMAIL, true, true);
        forgot(PHONE);
        reset(PHONE, smsCode(PHONE, 1), NEW).andExpect(status().isNoContent());

        verify(email, timeout(WAIT))
                .send(
                        eq(EMAIL),
                        eq("Alerte de sécurité ParkiMarket"),
                        contains("mot de passe ParkiMarket vient d'être modifié"));
        // Le SMS n'a servi qu'au code.
        verify(sms, after(SILENCE).times(1)).send(eq(PHONE), anyString());
    }

    @Test
    void sec10_alertsBySmsWithoutAProvenEmail() throws Exception {
        account(PHONE, null, true, false);
        forgot(PHONE);
        reset(PHONE, smsCode(PHONE, 1), NEW).andExpect(status().isNoContent());

        verify(sms, timeout(WAIT).times(2)).send(eq(PHONE), anyString());
        verify(sms).send(eq(PHONE), contains("mot de passe ParkiMarket vient d'être modifié"));
    }

    @Test
    void sec10_sendsNoAlertWhenTheCodeIsWrong() throws Exception {
        account(PHONE, EMAIL, true, true);
        forgot(PHONE);
        smsCode(PHONE, 1);

        reset(PHONE, "0000000", NEW).andExpect(status().isBadRequest());

        verify(email, after(SILENCE).never()).send(eq(EMAIL), eq("Alerte de sécurité ParkiMarket"), anyString());
    }

    @Test
    void fCli03_copiesTheCodeToAProvenEmailOnly() throws Exception {
        account(PHONE, EMAIL, true, true);

        forgot(PHONE);

        assertThat(emailCode(EMAIL, 1)).isEqualTo(smsCode(PHONE, 1));
    }

    @Test
    void fCli03_neverSendsToAnUnprovenEmail() throws Exception {
        account(PHONE, EMAIL, true, false);

        forgot(PHONE);

        smsCode(PHONE, 1);
        verify(email, after(SILENCE).never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void fCli03_usesTheEmailForANumberOutsideTheSmsCountries() throws Exception {
        account("+33612345678", EMAIL, false, true);

        forgot(EMAIL);

        reset(EMAIL, emailCode(EMAIL, 1), NEW).andExpect(status().isNoContent());
        verify(sms, never()).send(anyString(), anyString());
    }

    @Test
    void fCli03_behavesTheSameForAnUnknownIdentifier() throws Exception {
        account(PHONE, null, true, false);

        List<String> known = journey(PHONE);
        List<String> unknown = journey(UNKNOWN);

        assertThat(unknown).isEqualTo(known);
        verify(sms, after(SILENCE).never()).send(eq(UNKNOWN), anyString());
    }

    @Test
    void fCli03_sendsNothingToASuspendedAccount() throws Exception {
        account(PHONE, null, true, false);
        jdbc.sql("UPDATE users SET status = 'SUSPENDU'").update();

        forgot(PHONE).andExpect(status().isAccepted());

        verify(sms, after(SILENCE).never()).send(anyString(), anyString());
    }

    @Test
    void fCli03_answersTheSameWhenTheSendingFails() throws Exception {
        account(PHONE, EMAIL, true, true);
        doThrow(new IllegalStateException("panne")).when(sms).send(eq(PHONE), any());

        forgot(PHONE).andExpect(status().isAccepted());

        emailCode(EMAIL, 1);
    }

    @Test
    void sec04_sendsAtMostThreeCodesAnHourToAnAccountWhateverTheIdentifier() throws Exception {
        account(PHONE, EMAIL, true, true);
        for (int i = 0; i < 3; i++) {
            forgot(EMAIL).andExpect(status().isAccepted());
        }
        smsCode(PHONE, 3);

        // Par l'autre identifiant : même réponse, mais plus rien ne part.
        forgot(PHONE).andExpect(status().isAccepted());

        verify(sms, after(SILENCE).times(3)).send(eq(PHONE), anyString());
    }

    @Test
    void sec04_aThirdPartyCannotUseUpTheOwnersCodes() throws Exception {
        account(PHONE, null, true, false);
        for (int i = 0; i < 3; i++) {
            forgot(PHONE, ATTACKER).andExpect(status().isAccepted());
        }
        forgot(PHONE, ATTACKER).andExpect(status().isTooManyRequests());
        smsCode(PHONE, 3);

        forgot(PHONE).andExpect(status().isAccepted());

        reset(PHONE, smsCode(PHONE, 4), NEW).andExpect(status().isNoContent());
    }

    @Test
    void sec04_capsAnAccountAtTenCodesPerHourAcrossAddressesAndIdentifiers() throws Exception {
        account(PHONE, EMAIL, true, true);
        for (int i = 1; i <= 10; i++) {
            forgot(PHONE, "198.51.100." + i).andExpect(status().isAccepted());
        }

        forgot(PHONE, "198.51.100.200").andExpect(status().isTooManyRequests());
        // Par l'autre identifiant : acceptée sans le dire, mais plus rien ne part.
        forgot(EMAIL, "198.51.100.201").andExpect(status().isAccepted());

        verify(sms, after(SILENCE).times(10)).send(eq(PHONE), anyString());
    }

    @Test
    void sec05_aNewRequestCancelsThePreviousCodeAndRestoresTheAttempts() throws Exception {
        account(PHONE, null, true, false);
        forgot(PHONE);
        String first = smsCode(PHONE, 1);
        for (int i = 0; i < 5; i++) {
            reset(PHONE, "0000000", NEW);
        }
        reset(PHONE, first, NEW).andExpect(jsonPath("$.code").value("OTP_TOO_MANY_ATTEMPTS"));

        forgot(PHONE);

        reset(PHONE, smsCode(PHONE, 2), NEW).andExpect(status().isNoContent());
    }

    @Test
    void fCli03_aResetCancelsTheCodeAskedWithTheOtherIdentifier() throws Exception {
        account(PHONE, EMAIL, true, true);
        forgot(PHONE);
        String byPhone = smsCode(PHONE, 1);
        forgot(EMAIL);
        String byEmail = emailCode(EMAIL, 2);

        reset(EMAIL, byEmail, NEW).andExpect(status().isNoContent());

        reset(PHONE, byPhone, "Autre2028").andExpect(jsonPath("$.code").value("OTP_INVALID"));
    }

    @Test
    void fCli03_staysPossibleDuringALoginBlockAndLiftsIt() throws Exception {
        account(PHONE, null, true, false);
        for (int address = 1; address <= 4; address++) {
            for (int i = 0; i < 5; i++) {
                login(PHONE, "Mauvais2026", "198.51.100." + address);
            }
        }
        login(PHONE, OLD).andExpect(status().isTooManyRequests());

        forgot(PHONE).andExpect(status().isAccepted());
        reset(PHONE, smsCode(PHONE, 1), NEW).andExpect(status().isNoContent());

        login(PHONE, NEW).andExpect(status().isOk());
        login(PHONE, NEW, "198.51.100.1").andExpect(status().isOk());
    }

    @Test
    void sec01_aRefusedPasswordDoesNotConsumeTheCode() throws Exception {
        account(PHONE, null, true, false);
        forgot(PHONE);
        String code = smsCode(PHONE, 1);

        reset(PHONE, code, "faible").andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
        reset(PHONE, code, NEW).andExpect(status().isNoContent());
        reset(PHONE, code, "Autre2028").andExpect(jsonPath("$.code").value("OTP_INVALID"));
    }

    @Test
    void fCli03_theCodeLastsTenMinutes() throws Exception {
        account(PHONE, null, true, false);
        forgot(PHONE);
        String code = smsCode(PHONE, 1);

        clock.advance(Duration.ofMinutes(10));

        reset(PHONE, code, NEW).andExpect(jsonPath("$.code").value("OTP_EXPIRED"));
    }

    /** Suite d'essais faux puis de demandes : les réponses observables. */
    private List<String> journey(String identifier) throws Exception {
        List<String> answers = new ArrayList<>();
        answers.add(describe(reset(identifier, "000000", NEW)));
        answers.add(describe(forgot(identifier)));
        for (int i = 0; i < 6; i++) {
            // Sept chiffres : jamais juste, le parcours reste déterministe.
            answers.add(describe(reset(identifier, "0000000", NEW)));
        }
        answers.add(describe(forgot(identifier)));
        answers.add(describe(forgot(identifier)));
        answers.add(describe(forgot(identifier)));
        return answers;
    }

    private String describe(ResultActions result) throws Exception {
        var response = result.andReturn().getResponse();
        String body = response.getContentAsString();
        return response.getStatus() + " "
                + (body.isEmpty() ? "" : json.readTree(body).get("code").asString());
    }

    private void account(String phone, String address, boolean phoneVerified, boolean emailVerified) {
        users.create(new NewAccount(
                "Awa", "Diop", phone, address, passwordEncoder.encode(OLD), phoneVerified, emailVerified));
    }

    private ResultActions forgot(String identifier) throws Exception {
        return forgot(identifier, "192.0.2.10");
    }

    private ResultActions forgot(String identifier, String address) throws Exception {
        return send("/api/v1/auth/forgot-password", Map.of("identifier", identifier), address);
    }

    private ResultActions reset(String identifier, String code, String password) throws Exception {
        return send(
                "/api/v1/auth/reset-password",
                Map.of("identifier", identifier, "code", code, "newPassword", password),
                "192.0.2.10");
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return login(identifier, password, "192.0.2.10");
    }

    private ResultActions login(String identifier, String password, String address) throws Exception {
        return send("/api/v1/auth/login", Map.of("identifier", identifier, "password", password), address);
    }

    private ResultActions send(String path, Object body, String address) throws Exception {
        return mvc.perform(post(path)
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private String smsCode(String phone, int sends) {
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(sms, timeout(WAIT).times(sends)).send(eq(phone), message.capture());
        return codeIn(message.getValue());
    }

    private String emailCode(String address, int sends) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(email, timeout(WAIT).times(sends)).send(eq(address), anyString(), body.capture());
        return codeIn(body.getValue());
    }

    private static String codeIn(String message) {
        Matcher matcher = CODE.matcher(message);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }
}
