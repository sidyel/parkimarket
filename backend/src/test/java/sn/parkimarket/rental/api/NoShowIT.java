package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.MutableClock;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.notification.application.SmsSender;
import sn.parkimarket.rental.application.NoShowService;

/**
 * 8.4, RG-21, RG-22 : client non présenté. La part remboursable de ce qui est payé en ligne part tout de suite (barème
 * « après le début » de la politique) ; la part gardée reste bloquée 48 h (réglage) puis est libérée, commission au taux
 * figé. Le client peut contester ; l'administrateur confirme l'absence ou l'annule (remboursement à 100 %).
 *
 * <p>Location de 2 jours à 37 500 FCFA = 75 000 FCFA ; commission de 10 %.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class NoShowIT extends MoneyIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class TimeConfiguration {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now());
        }
    }

    @Autowired
    private MutableClock clock;

    @Autowired
    private NoShowService noShows;

    @MockitoBean
    private SmsSender sms;

    @BeforeEach
    void realTime() {
        clock.advance(Duration.between(clock.instant(), Instant.now()));
    }

    /** Le client ne s'est pas présenté : le début est passé et le délai de tolérance aussi. */
    private ResultActions declareAbsent(String reservation) throws Exception {
        jdbc.sql("UPDATE reservations SET start_at = now() - interval '3 hours',"
                        + " end_at = now() + interval '2 days', no_show_at = now() - interval '1 hour'"
                        + " WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        return action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/no-show");
    }

    private ResultActions contest(String token, String reservation) throws Exception {
        return mvc.perform(post("/api/v1/me/reservations/" + reservation + "/no-show-contest")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"));
    }

    private ResultActions decide(String reservation, String decision, String note) throws Exception {
        UUID alert = jdbc.sql("SELECT id FROM admin_alerts WHERE type = 'RENTAL_NO_SHOW_CONTESTED'"
                        + " AND entity_id = CAST(:id AS uuid) AND resolved_at IS NULL")
                .param("id", reservation)
                .query(UUID.class)
                .single();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("note", note);
        body.put("decision", decision);
        return mvc.perform(post("/api/v1/admin/alerts/" + alert + "/handle")
                .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private long retained() {
        return count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'RETENUE'");
    }

    private long released() {
        return count("SELECT coalesce(sum(amount), 0) FROM payouts");
    }

    private long refunded() {
        return count("SELECT coalesce(sum(amount), 0) FROM refunds");
    }

    @Test
    void r8_4_aSoftPolicyRefundsHalfAtOnceAndKeepsTheOtherHalfBlockedDuringTheContestDelay() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NON_PRESENTE"));
        // La moitié part tout de suite ; l'autre moitié est bloquée, sans commission ni reversement.
        assertThat(refunded()).isEqualTo(37_500);
        assertThat(retained()).isZero();
        assertThat(released()).isZero();
        assertThat(count("SELECT no_show_count FROM users WHERE phone = '" + CLIENT + "'"))
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT no_show_contest_until > now() + interval '47 hours' FROM reservations")
                        .query(Boolean.class)
                        .single())
                .isTrue();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get(
                                "/api/v1/me/reservations/" + reservation)
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.deadlines.noShowContest").exists());
    }

    @Test
    void r8_4_theClientIsToldTheRefundedAmountTheKeptAmountAndTheDeadlineByAppAndSms() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE type = 'NO_SHOW_DECLARED'")
                        .query(String.class)
                        .single())
                .contains("37\u202f500")
                .contains("contester");
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        Mockito.verify(sms, Mockito.timeout(5_000).atLeastOnce())
                .send(org.mockito.ArgumentMatchers.eq(CLIENT), text.capture());
        assertThat(text.getAllValues())
                .anySatisfy(message -> assertThat(message)
                        .contains("Remboursé")
                        .contains("gardé")
                        .contains("37\u202f500")
                        .containsPattern("\\d{1,2}/\\d{2}/\\d{4} à \\d{2}:\\d{2}"));
    }

    @Test
    void r8_4_withoutContestationTheKeptHalfIsReleasedWhenTheDelayEndsWithCommissionAtTheFrozenRate() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation).andExpect(status().isOk());
        // Juste avant l'heure limite : rien ne bouge.
        clock.advance(Duration.ofHours(47));
        assertThat(noShows.settleElapsed()).isZero();
        assertThat(released()).isZero();
        // Après : 37 500 gardés, commission 10 % = 3 750, reversement 33 750 (RG-21).
        clock.advance(Duration.ofHours(2));
        assertThat(noShows.settleElapsed()).isEqualTo(1);
        assertThat(retained()).isEqualTo(3_750);
        assertThat(released()).isEqualTo(33_750);
        assertThat(jdbc.sql("SELECT no_show_decision FROM reservations")
                        .query(String.class)
                        .single())
                .isEqualTo("CONFIRMEE");
        // Rejoué : rien n'est doublé.
        assertThat(noShows.settleElapsed()).isZero();
        assertThat(released()).isEqualTo(33_750);
        // Trop tard pour contester.
        contest(token(CLIENT), reservation)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NO_SHOW_CONTEST_CLOSED"));
    }

    @Test
    void r8_4_aModeratePolicyBehavesLikeTheSoftOneAfterTheStart() throws Exception {
        policy("MODEREE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation).andExpect(status().isOk());
        assertThat(refunded()).isEqualTo(37_500);
        clock.advance(Duration.ofHours(49));
        noShows.settleElapsed();
        assertThat(retained()).isEqualTo(3_750);
        assertThat(released()).isEqualTo(33_750);
    }

    @Test
    void r8_4_aStrictPolicyRefundsNothingAndKeepsTheWholeAmountBlockedThenReleased() throws Exception {
        policy("STRICTE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation).andExpect(status().isOk());
        assertThat(refunded()).isZero();
        assertThat(released()).isZero();
        clock.advance(Duration.ofHours(49));
        noShows.settleElapsed();
        assertThat(retained()).isEqualTo(7_500);
        assertThat(released()).isEqualTo(67_500);
    }

    @Test
    void rg22_inMixedModeOnlyTheKeptDepositCountsAndNothingIsDueOnTheBalance() throws Exception {
        policy("SOUPLE", null, 20);
        String reservation = reserve("MIXTE", 0);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-absence-01"))));
        assertThat(count("SELECT online_amount FROM reservations")).isEqualTo(15_000);
        declareAbsent(reservation).andExpect(status().isOk());
        // Acompte de 15 000 rendu à moitié ; le solde à encaisser est annulé.
        assertThat(refunded()).isEqualTo(7_500);
        assertThat(jdbc.sql("SELECT status FROM payments WHERE mode = 'ESPECES'")
                        .query(String.class)
                        .single())
                .isEqualTo("ANNULE");
        clock.advance(Duration.ofHours(49));
        noShows.settleElapsed();
        assertThat(retained()).isEqualTo(750);
        assertThat(released()).isEqualTo(6_750);
        assertThat(count("SELECT count(*) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isZero();
    }

    @Test
    void rg22_aDirectPaymentNeverCollectedOwesNothingButTheAbsenceCanStillBeContested() throws Exception {
        String reservation = reserve("ESPECES", 0);
        declareAbsent(reservation).andExpect(status().isOk());
        assertThat(refunded()).isZero();
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(count("SELECT count(*) FROM payouts")).isZero();
        assertThat(count("SELECT no_show_count FROM users WHERE phone = '" + CLIENT + "'"))
                .isEqualTo(1);
        // L'absence compte dans la limite de 2 : le client la conteste, l'administrateur l'annule, le compteur revient.
        contest(token(CLIENT), reservation).andExpect(status().isOk());
        decide(reservation, "ABSENCE_ANNULEE", "Le client était sur place").andExpect(status().isOk());
        assertThat(count("SELECT no_show_count FROM users WHERE phone = '" + CLIENT + "'"))
                .isZero();
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
    }

    @Test
    void r8_4_aContestedAbsenceKeepsTheFundsBlockedAndRaisesOneAlert() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation).andExpect(status().isOk());
        contest(token(CLIENT), reservation).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'RENTAL_NO_SHOW_CONTESTED'"))
                .isEqualTo(1);
        // Un second clic ne double ni l'alerte ni la contestation.
        contest(token(CLIENT), reservation).andExpect(status().isConflict());
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'RENTAL_NO_SHOW_CONTESTED'"))
                .isEqualTo(1);
        // Le délai passe : les fonds restent bloqués tant que l'administrateur n'a pas décidé.
        clock.advance(Duration.ofHours(72));
        assertThat(noShows.settleElapsed()).isZero();
        assertThat(released()).isZero();
        assertThat(retained()).isZero();
    }

    @Test
    void r8_4_theAdministratorConfirmsTheAbsenceAndTheKeptFundsAreReleasedWithCommission() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation).andExpect(status().isOk());
        contest(token(CLIENT), reservation).andExpect(status().isOk());
        // Le motif est obligatoire.
        decide(reservation, "ABSENCE_CONFIRMEE", " ").andExpect(status().is4xxClientError());
        decide(reservation, "ABSENCE_CONFIRMEE", "Le véhicule est resté sans client")
                .andExpect(status().isOk());
        assertThat(retained()).isEqualTo(3_750);
        assertThat(released()).isEqualTo(33_750);
        assertThat(refunded()).isEqualTo(37_500);
        assertThat(count("SELECT no_show_count FROM users WHERE phone = '" + CLIENT + "'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'NO_SHOW_DECIDED'"))
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    void r8_4_theAdministratorCancelsTheAbsenceThenTheClientIsRefundedInFullWithoutCommission() throws Exception {
        policy("STRICTE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation).andExpect(status().isOk());
        assertThat(count("SELECT no_show_count FROM users WHERE phone = '" + CLIENT + "'"))
                .isEqualTo(1);
        contest(token(CLIENT), reservation).andExpect(status().isOk());
        decide(reservation, "ABSENCE_ANNULEE", "Le véhicule n'était pas disponible")
                .andExpect(status().isOk());
        assertThat(refunded()).isEqualTo(75_000);
        assertThat(retained()).isZero();
        assertThat(released()).isZero();
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(count("SELECT no_show_count FROM users WHERE phone = '" + CLIENT + "'"))
                .isZero();
        // L'alerte est traitée : une seconde décision n'est plus possible.
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE resolved_at IS NULL"))
                .isZero();
    }

    @Test
    void sec_onlyTheClientOfTheReservationCanContestItsAbsence() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        declareAbsent(reservation).andExpect(status().isOk());
        contest(token("+221775920003"), reservation).andExpect(status().isNotFound());
        contest(token(OWNER), reservation).andExpect(status().isNotFound());
        contest(token(OTHER_OWNER), reservation).andExpect(status().isNotFound());
        assertThat(count("SELECT count(*) FROM admin_alerts")).isZero();
        // Sans absence déclarée, rien à contester.
        String other = paid(10);
        contest(token(CLIENT), other).andExpect(status().isConflict());
    }
}
