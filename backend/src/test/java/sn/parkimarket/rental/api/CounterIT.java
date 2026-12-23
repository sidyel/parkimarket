package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.notification.application.SmsSender;

/**
 * F-PRO-35, F-CLI-43, F-PRO-36 : réservation au guichet (seul le téléphone est obligatoire, compte minimal et SMS
 * d'activation, commission comme une réservation normale) et QR code (jeton opaque, lu seulement par le personnel de
 * l'établissement).
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CounterIT extends MoneyIT {

    @MockitoBean
    private SmsSender sms;

    private static final String NEWCOMER = "+221775920055";

    private ResultActions counter(String token, String phone, String name) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("listingId", listing);
        body.put("start", LocalDateTime.now().minusMinutes(5).withNano(0).toString());
        body.put("end", LocalDateTime.now().plusDays(2).withNano(0).toString());
        body.put("phone", phone);
        if (name != null) {
            body.put("clientName", name);
        }
        return mvc.perform(post("/api/v1/owner/reservations/counter")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private String qr(String reservation) throws Exception {
        byte[] png = mvc.perform(get("/api/v1/me/reservations/" + reservation + "/qr")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        assertThat(png).startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');
        return jdbc.sql("SELECT 'PKM-' || qr_token FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(String.class)
                .single();
    }

    private ResultActions scan(String token, String code) throws Exception {
        return mvc.perform(post("/api/v1/owner/parkings/" + parking + "/qr/scan")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("code", code))));
    }

    @Test
    void fPro35_theSmsCarriesOnlyTheReferenceAndTheActivationLink() throws Exception {
        counter(token(OWNER), NEWCOMER, null).andExpect(status().isCreated());
        String reference = jdbc.sql("SELECT reference FROM reservations ORDER BY created_at DESC LIMIT 1")
                .query(String.class)
                .single();
        String vehicle = jdbc.sql("SELECT title FROM listings ORDER BY created_at DESC LIMIT 1")
                .query(String.class)
                .single();
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        Mockito.verify(sms, Mockito.timeout(5_000)).send(org.mockito.ArgumentMatchers.eq(NEWCOMER), message.capture());
        String text = message.getValue();
        assertThat(text).contains(reference).contains("/mot-de-passe-oublie?telephone=");
        // Ni le véhicule, ni les dates, ni un montant : le client n'a pas encore prouvé son numéro.
        assertThat(text).doesNotContain(vehicle).doesNotContainPattern("\\d{1,2}/\\d{1,2}|\\d{4}-\\d{2}-\\d{2}|FCFA");
    }

    @Test
    void fPro35_aClientWithoutAnAccountGetsAMinimalAccountAndAnSmsWithTheActivationLink() throws Exception {
        counter(token(OWNER), NEWCOMER, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.newAccount").value(true))
                .andExpect(jsonPath("$.reference").exists());

        assertThat(count("SELECT count(*) FROM users WHERE phone = '" + NEWCOMER + "'"))
                .isEqualTo(1);
        // Rien n'est tapé au guichet : le compte n'est pas prouvé, le client l'active plus tard.
        assertThat(jdbc.sql("SELECT phone_verified FROM users WHERE phone = '" + NEWCOMER + "'")
                        .query(Boolean.class)
                        .single())
                .isFalse();
        String reservation = jdbc.sql("SELECT id::text FROM reservations ORDER BY created_at DESC LIMIT 1")
                .query(String.class)
                .single();
        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
        assertThat(jdbc.sql("SELECT payment_mode FROM reservations WHERE id = CAST(:id AS uuid)")
                        .param("id", reservation)
                        .query(String.class)
                        .single())
                .isEqualTo("ESPECES");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'COUNTER_RESERVATION'"))
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT channels FROM notifications WHERE type = 'COUNTER_RESERVATION'")
                        .query(String.class)
                        .single())
                .contains("SMS");
    }

    @Test
    void fPro35_anExistingClientIsReusedAndOnlyThePhoneIsRequired() throws Exception {
        long before = count("SELECT count(*) FROM users");
        counter(token(OWNER), CLIENT, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.newAccount").value(false));
        assertThat(count("SELECT count(*) FROM users")).isEqualTo(before);
        counter(token(OWNER), "pas-un-numero", null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COUNTER_PHONE_INVALID"));
    }

    @Test
    void fPro35_theCounterReservationBlocksTheCalendarAndOwesTheCommissionAsAnyDirectPayment() throws Exception {
        counter(token(OWNER), NEWCOMER, "Awa Diallo").andExpect(status().isCreated());
        // Les dates sont prises : une seconde réservation, au guichet ou en ligne, est refusée.
        counter(token(OWNER), CLIENT, null).andExpect(status().isConflict());
        String reservation = jdbc.sql("SELECT id::text FROM reservations ORDER BY created_at DESC LIMIT 1")
                .query(String.class)
                .single();
        assertThat(jdbc.sql("SELECT first_name || ' ' || last_name FROM users WHERE phone = '" + NEWCOMER + "'")
                        .query(String.class)
                        .single())
                .isEqualTo("Awa Diallo");
        // Le taux est figé comme pour toute réservation, et l'encaissement sur place doit la commission.
        assertThat(count("SELECT commission_rate_bp FROM reservations WHERE id = CAST('" + reservation + "' AS uuid)"))
                .isPositive();
        cash(token(OWNER), reservation, totalOf(reservation)).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isEqualTo(1);
    }

    private long totalOf(String reservation) {
        return count("SELECT total_amount FROM reservations WHERE id = CAST('" + reservation + "' AS uuid)");
    }

    @Test
    void sec_onlyTheStaffOfTheEstablishmentCountersAndScans() throws Exception {
        counter(token(OTHER_OWNER), NEWCOMER, null).andExpect(status().isNotFound());
        counter(token(CLIENT), NEWCOMER, null).andExpect(status().isForbidden());
    }

    @Test
    void fCli43_theQrCodeCarriesAnOpaqueTokenAndIsStable() throws Exception {
        String reservation = paid(0);
        String code = qr(reservation);
        assertThat(code).startsWith("PKM-").doesNotContain(reservation);
        assertThat(code.length()).isGreaterThan(30);
        assertThat(qr(reservation)).isEqualTo(code);
        // Un client ne lit pas le QR code d'un autre.
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/qr")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
    }

    @Test
    void fPro36_theStaffScansAndOpensTheReservationButNobodyElseDoes() throws Exception {
        String reservation = paid(0);
        String code = qr(reservation);
        scan(token(OWNER), code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservationId").value(reservation))
                .andExpect(jsonPath("$.status").value("CONFIRMEE"));
        // Sans le préfixe, le jeton seul marche aussi.
        scan(token(OWNER), code.substring(4)).andExpect(status().isOk());
        // Un code inconnu, celui d'un autre établissement et un client : même refus.
        scan(token(OWNER), "PKM-inconnu").andExpect(status().isNotFound());
        scan(token(OTHER_OWNER), code).andExpect(status().isNotFound());
        scan(token(CLIENT), code).andExpect(status().isForbidden());
    }
}
