package sn.parkimarket.auth.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.MutableClock;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.notification.application.EmailSender;
import sn.parkimarket.notification.application.SmsSender;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-CLI-01 de bout en bout, sur une vraie base. */
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RegistrationIT.TimeConfiguration.class})
@SpringBootTest
@AutoConfigureMockMvc
class RegistrationIT {

    private static final String PHONE = "+221771234567";
    private static final String FRENCH_PHONE = "+33612345678";
    private static final Pattern CODE = Pattern.compile("\\b([0-9]{6})\\b");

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

    @MockitoBean
    private SmsSender sms;

    @MockitoBean
    private EmailSender email;

    @BeforeEach
    void emptyAccounts() {
        jdbc.sql("DELETE FROM otp_codes").update();
        jdbc.sql("DELETE FROM users").update();
        jdbc.sql("DELETE FROM pending_registrations").update();
    }

    @org.junit.jupiter.api.AfterEach
    void termsBackToDraft() {
        jdbc.sql("UPDATE content_pages SET published = false WHERE slug = 'cgu'")
                .update();
    }

    @Test
    void fCli01_noTermsAreRecordedWhileTheyAreNotPublished() throws Exception {
        mvc.perform(get("/api/v1/public/registration-options"))
                .andExpect(jsonPath("$.termsPublished").value(false));
        String id = registrationId(register(PHONE, null).andExpect(status().isCreated()));
        verifyCode(id, lastSmsCode(PHONE)).andExpect(status().isNoContent());

        assertThat(column("terms_revision")).isNull();
    }

    @Test
    void fCli01_signingUpRecordsTheRevisionOfThePublishedTermsWithoutAnyCheckbox() throws Exception {
        jdbc.sql("UPDATE content_pages SET published = true, revision = 4 WHERE slug = 'cgu'")
                .update();
        mvc.perform(get("/api/v1/public/registration-options"))
                .andExpect(jsonPath("$.termsPublished").value(true));
        String id = registrationId(register(PHONE, null).andExpect(status().isCreated()));
        // Les CGU changent entre la demande et le code : c'est la version affichée à l'inscription qui compte.
        jdbc.sql("UPDATE content_pages SET revision = 5 WHERE slug = 'cgu'").update();
        verifyCode(id, lastSmsCode(PHONE)).andExpect(status().isNoContent());

        assertThat(column("terms_revision")).isEqualTo("4");
        assertThat(column("terms_accepted_at")).isNotNull();
        jdbc.sql("UPDATE content_pages SET revision = 1 WHERE slug = 'cgu'").update();
    }

    @Test
    void fCli01_registersThenValidatesThePhoneWithTheSmsCode() throws Exception {
        String id = registrationId(register(PHONE, "awa@example.sn")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channel").value("SMS"))
                .andExpect(jsonPath("$.destination").value("+221•••••••67")));

        // La copie ne part jamais vers une adresse non vérifiée.
        verify(email, never()).send(anyString(), anyString(), anyString());
        verifyCode(id, lastSmsCode(PHONE)).andExpect(status().isNoContent());

        assertThat(column("phone_verified")).isEqualTo("true");
        assertThat(column("email_verified")).isEqualTo("false");
        assertThat(jdbc.sql("SELECT role FROM user_roles").query(String.class).list())
                .containsExactly("CLIENT");
    }

    @Test
    void sec01_storesABcryptHashAtCostTwelve() throws Exception {
        register(PHONE, null).andExpect(status().isCreated());

        assertThat(jdbc.sql("SELECT password_hash FROM pending_registrations")
                        .query(String.class)
                        .single())
                .startsWith("$2a$12$")
                .doesNotContain("Dakar2026");
    }

    @Test
    void sec01_refusesAWeakPassword() throws Exception {
        register(PHONE, null, "motdepasse")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
    }

    @Test
    void sec05_storesTheCodeHashed() throws Exception {
        register(PHONE, null).andExpect(status().isCreated());

        String hash =
                jdbc.sql("SELECT code_hash FROM otp_codes").query(String.class).single();
        assertThat(hash).startsWith("$2a$").doesNotContain(lastSmsCode(PHONE));
    }

    @Test
    void sec05_countsWrongAttemptsAndLocksTheCodeAfterFive() throws Exception {
        String id = registrationId(register(PHONE, null));
        String code = lastSmsCode(PHONE);
        String wrong = code.equals("000000") ? "111111" : "000000";

        for (int i = 0; i < 4; i++) {
            verifyCode(id, wrong).andExpect(jsonPath("$.code").value("OTP_INVALID"));
        }
        verifyCode(id, wrong).andExpect(jsonPath("$.code").value("OTP_TOO_MANY_ATTEMPTS"));
        verifyCode(id, code).andExpect(jsonPath("$.code").value("OTP_TOO_MANY_ATTEMPTS"));

        assertThat(jdbc.sql("SELECT attempts FROM otp_codes")
                        .query(Integer.class)
                        .single())
                .isEqualTo(5);
    }

    @Test
    void sec05_refusesACodeAfterTenMinutes() throws Exception {
        String id = registrationId(register(PHONE, null));

        clock.advance(Duration.ofMinutes(10));

        verifyCode(id, lastSmsCode(PHONE)).andExpect(jsonPath("$.code").value("OTP_EXPIRED"));
    }

    @Test
    void sec04_allowsThreeCodesPerHourPerRecipientAndAddress() throws Exception {
        String id = registrationId(register(PHONE, null));
        resend(id).andExpect(status().isOk());
        resend(id).andExpect(status().isOk());

        resend(id)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("OTP_RATE_LIMITED"));
        // Se réinscrire ne remet pas le compteur à zéro.
        register(PHONE, null).andExpect(status().isTooManyRequests());
        // Une autre adresse IP garde son propre quota pour le même numéro.
        resend(id, "203.0.113.9").andExpect(status().isOk());

        clock.advance(Duration.ofHours(1).plusSeconds(1));
        register(PHONE, null).andExpect(status().isCreated());
    }

    @Test
    void sec04_capsTheCodesOfARecipientAtTenPerHourAcrossAddresses() throws Exception {
        String id = registrationId(register(PHONE, null));
        for (int i = 1; i < 10; i++) {
            resend(id, "198.51.100." + i).andExpect(status().isOk());
        }

        resend(id, "198.51.100.200")
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("OTP_RATE_LIMITED"));
        // Les autres destinataires ne sont pas concernés.
        register("+221781111111", null).andExpect(status().isCreated());
    }

    @Test
    void sec04_followsTheSendLimitsFromTheSettings() throws Exception {
        setting("security.otp.max_sends_per_hour", "1");
        setting("security.otp.max_sends_per_target_hour", "2");
        try {
            String id = registrationId(register(PHONE, null));
            resend(id).andExpect(status().isTooManyRequests());
            resend(id, "203.0.113.9").andExpect(status().isOk());
            resend(id, "203.0.113.10").andExpect(status().isTooManyRequests());
        } finally {
            setting("security.otp.max_sends_per_hour", "3");
            setting("security.otp.max_sends_per_target_hour", "10");
        }
    }

    @Test
    void sec05_aNewRequestCancelsTheCodeAndRestoresTheAttempts() throws Exception {
        String id = registrationId(register(PHONE, null));
        String first = lastSmsCode(PHONE);
        String wrong = first.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            verifyCode(id, wrong);
        }
        verifyCode(id, first).andExpect(jsonPath("$.code").value("OTP_TOO_MANY_ATTEMPTS"));

        resend(id).andExpect(status().isOk());

        assertThat(jdbc.sql("SELECT count(*) FROM otp_codes WHERE consumed_at IS NULL AND attempts = 0")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        verifyCode(id, lastSmsCode(PHONE)).andExpect(status().isNoContent());
    }

    @Test
    void sec05_aNewCodeReplacesThePreviousOne() throws Exception {
        String id = registrationId(register(PHONE, null));
        String first = lastSmsCode(PHONE);
        resend(id).andExpect(status().isOk());
        String second = lastSmsCode(PHONE);

        if (!first.equals(second)) {
            verifyCode(id, first).andExpect(status().isBadRequest());
        }
        verifyCode(id, second).andExpect(status().isNoContent());
    }

    @Test
    void fCli01_neverRevealsThatThePhoneAlreadyHasAnAccount() throws Exception {
        JsonNode first = body(register(PHONE, null).andExpect(status().isCreated()));
        verifyCode(first.get("registrationId").asString(), lastSmsCode(PHONE)).andExpect(status().isNoContent());

        JsonNode again = body(register("+221 77 123 45 67", null).andExpect(status().isCreated()));

        // Même réponse que pour une première inscription ; seul le message reçu change.
        assertThat(again.propertyNames()).containsExactlyElementsOf(first.propertyNames());
        assertThat(again.get("channel")).isEqualTo(first.get("channel"));
        assertThat(again.get("destination")).isEqualTo(first.get("destination"));
        assertThat(lastSms(PHONE))
                .isEqualTo("Vous avez déjà un compte ParkiMarket. Connectez-vous ou réinitialisez votre mot de passe.");
        // La suite se comporte comme une inscription au code faux.
        String id = again.get("registrationId").asString();
        verifyCode(id, "000000")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OTP_INVALID"));
        resend(id).andExpect(status().isOk());
        assertThat(count("users")).isEqualTo(1);
    }

    @Test
    void fCli01_neverRevealsThatTheEmailAlreadyHasAnAccount() throws Exception {
        String id = registrationId(register(FRENCH_PHONE, "awa@example.sn"));
        verifyCode(id, lastEmailCode("awa@example.sn")).andExpect(status().isNoContent());

        register("+32470123456", "AWA@example.sn")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channel").value("EMAIL"))
                .andExpect(jsonPath("$.destination").value("a•••@example.sn"));

        assertThat(lastEmail("awa@example.sn")).startsWith("Vous avez déjà un compte ParkiMarket.");
        assertThat(count("users")).isEqualTo(1);
    }

    @Test
    void fCli01_anUnprovenEmailBlocksNobodyAndTellsNothing() throws Exception {
        String id = registrationId(register(FRENCH_PHONE, "awa@example.sn"));
        verifyCode(id, lastEmailCode("awa@example.sn"));

        // Inscription par SMS avec l'adresse d'autrui : elle se déroule normalement.
        String other = registrationId(register(PHONE, "awa@example.sn").andExpect(status().isCreated()));
        verifyCode(other, lastSmsCode(PHONE)).andExpect(status().isNoContent());

        assertThat(jdbc.sql("SELECT count(*) FROM users WHERE email_verified")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
    }

    @Test
    void fCli01_aThirdPartyCannotCancelOrHijackAPendingRegistration() throws Exception {
        String mine = registrationId(register(PHONE, null));
        String myCode = lastSmsCode(PHONE);
        String theirs = registrationId(register(PHONE, null));

        verifyCode(mine, myCode).andExpect(status().isNoContent());

        verifyCode(theirs, lastSmsCode(PHONE)).andExpect(jsonPath("$.code").value("REGISTRATION_NOT_FOUND"));
        assertThat(count("users")).isEqualTo(1);
        assertThat(count("pending_registrations")).isZero();
    }

    @Test
    void fCli01_forgetsRegistrationsNeverValidated() throws Exception {
        register(PHONE, null);

        clock.advance(Duration.ofHours(25));
        register("+221781234567", null);

        assertThat(count("pending_registrations")).isEqualTo(1);
    }

    @Test
    void fCli01_sendsTheCodeByEmailOutsideTheSmsCountries() throws Exception {
        String id = registrationId(register(FRENCH_PHONE, "moussa@example.fr")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.channel").value("EMAIL"))
                .andExpect(jsonPath("$.destination").value("m•••@example.fr")));

        verify(sms, never()).send(anyString(), anyString());
        verifyCode(id, lastEmailCode("moussa@example.fr")).andExpect(status().isNoContent());

        assertThat(column("email_verified")).isEqualTo("true");
        assertThat(column("phone_verified")).isEqualTo("false");
    }

    @Test
    void fCli01_requiresAnEmailOutsideTheSmsCountries() throws Exception {
        register(FRENCH_PHONE, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("EMAIL_REQUIRED"));
    }

    @Test
    void fCli01_followsTheCountryListFromTheSettings() throws Exception {
        setSmsCountries("[\"SN\",\"FR\"]");
        try {
            register(FRENCH_PHONE, null).andExpect(jsonPath("$.channel").value("SMS"));
            mvc.perform(get("/api/v1/public/registration-options"))
                    .andExpect(jsonPath("$.smsCountries[1]").value("FR"))
                    .andExpect(jsonPath("$.passwordMinLength").value(8))
                    .andExpect(jsonPath("$.otpLength").value(6));
        } finally {
            setSmsCountries("[\"SN\"]");
        }
    }

    @Test
    void fCli01_refusesAnInvalidPhoneAndMissingFields() throws Exception {
        register("771234567", null).andExpect(jsonPath("$.code").value("INVALID_PHONE"));
        mvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }

    @Test
    void fCli01_keepsNoAccountWhenTheCodeCannotBeSent() throws Exception {
        doThrow(new IllegalStateException("fournisseur indisponible")).when(sms).send(eq(PHONE), any());

        register(PHONE, null)
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.code").value("OTP_DELIVERY_FAILED"));

        assertThat(count("pending_registrations")).isZero();
    }

    private ResultActions register(String phone, String address) throws Exception {
        return register(phone, address, "Dakar2026");
    }

    private ResultActions register(String phone, String address, String password) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("firstName", "Awa");
        body.put("lastName", "Diop");
        body.put("phone", phone);
        body.put("email", address);
        body.put("password", password);
        return send("/api/v1/auth/register", body);
    }

    private ResultActions verifyCode(String registrationId, String code) throws Exception {
        return send("/api/v1/auth/verify-otp", Map.of("registrationId", registrationId, "code", code));
    }

    private ResultActions resend(String registrationId) throws Exception {
        return send("/api/v1/auth/resend-otp", Map.of("registrationId", registrationId));
    }

    private ResultActions resend(String registrationId, String address) throws Exception {
        return mvc.perform(post("/api/v1/auth/resend-otp")
                .with(request -> {
                    request.setRemoteAddr(address);
                    return request;
                })
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("registrationId", registrationId))));
    }

    private void setting(String key, String value) {
        jdbc.sql("UPDATE settings SET value = :value WHERE key = :key")
                .param("value", value)
                .param("key", key)
                .update();
    }

    private ResultActions send(String path, Object body) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body)));
    }

    private String registrationId(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString())
                .get("registrationId")
                .asString();
    }

    private String lastSmsCode(String phone) {
        return codeIn(lastSms(phone));
    }

    private String lastEmailCode(String address) {
        return codeIn(lastEmail(address));
    }

    private String lastSms(String phone) {
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(sms, atLeastOnce()).send(eq(phone), message.capture());
        return message.getValue();
    }

    private String lastEmail(String address) {
        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(email, atLeastOnce()).send(eq(address), anyString(), body.capture());
        return body.getValue();
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    private static String codeIn(String message) {
        Matcher matcher = CODE.matcher(message);
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    private void setSmsCountries(String value) {
        jdbc.sql("UPDATE settings SET value = :value WHERE key = 'sms.allowed_countries'")
                .param("value", value)
                .update();
    }

    private String column(String name) {
        return jdbc.sql("SELECT CAST(" + name + " AS text) FROM users")
                .query((row, index) -> row.getString(1))
                .list()
                .getFirst();
    }
}
