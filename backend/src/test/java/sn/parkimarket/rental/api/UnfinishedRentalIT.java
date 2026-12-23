package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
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
import sn.parkimarket.rental.application.UnfinishedRentalService;

/**
 * 9.6, RG-21, RG-22 (décision du 23/12/2026) : une location restée CONFIRMEE après sa fin prévue donne une seule alerte
 * 24 h après, pour tous les modes de paiement ; l'administrateur décide avec un motif : elle n'a pas eu lieu (client
 * remboursé à 100 %, aucune commission, ANNULEE_PARKING) ou elle a eu lieu (fonds libérés, commission au taux figé,
 * TERMINEE). Location de 2 jours = 75 000 FCFA ; commission de 10 %.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class UnfinishedRentalIT extends MoneyIT {

    @Autowired
    private UnfinishedRentalService unfinished;

    @Autowired
    private sn.parkimarket.rental.application.CashFollowUpService followUp;

    @MockitoBean
    private SmsSender sms;

    /** La fin prévue est passée depuis `hours` heures, sans remise ni absence. */
    private void endedHoursAgo(String reservation, int hours) {
        endedHoursAgo(reservation, hours, 0);
    }

    /** `slot` décale la période pour que deux réservations du même test ne se chevauchent pas. */
    private void endedHoursAgo(String reservation, int hours, int slot) {
        jdbc.sql("UPDATE reservations SET start_at = now() - make_interval(hours => :h + 48),"
                        + " end_at = now() - make_interval(hours => :h) WHERE id = CAST(:id AS uuid)")
                .param("h", hours + slot * 100)
                .param("id", reservation)
                .update();
    }

    private ResultActions decide(String reservation, String decision, String note) throws Exception {
        UUID alert = jdbc.sql("SELECT id FROM admin_alerts WHERE type = 'RENTAL_UNFINISHED'"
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

    private long alerts() {
        return count("SELECT count(*) FROM admin_alerts WHERE type = 'RENTAL_UNFINISHED' AND resolved_at IS NULL");
    }

    private long retained() {
        return count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'RETENUE'");
    }

    private long released() {
        return count("SELECT coalesce(sum(amount), 0) FROM payouts");
    }

    @Test
    void s9_6_oneAlertIsCreated24HoursAfterTheEndForEveryPaymentModeAndNothingIsReleased() throws Exception {
        String direct = reserve("ESPECES", 20);
        policy("SOUPLE", null, 20);
        String online = paid(0);
        String mixed = reserve("MIXTE", 10);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), mixed, "cle-fin-001"))));
        String early = paid(30);
        endedHoursAgo(online, 25, 1);
        endedHoursAgo(mixed, 30, 2);
        endedHoursAgo(direct, 50, 3);
        endedHoursAgo(early, 23); // pas encore 24 h
        assertThat(unfinished.alertDue()).isEqualTo(3);
        assertThat(alerts()).isEqualTo(3);
        // Une seule alerte par réservation, même si la tâche repasse ; rien n'est libéré ni remboursé.
        assertThat(unfinished.alertDue()).isZero();
        assertThat(alerts()).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM payouts")).isZero();
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(count("SELECT count(*) FROM reservations WHERE status = 'CONFIRMEE'"))
                .isEqualTo(4);
        // L'établissement est prévenu par l'application et par SMS.
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RENTAL_UNFINISHED'"))
                .isEqualTo(3);
        ArgumentCaptor<String> text = ArgumentCaptor.forClass(String.class);
        Mockito.verify(sms, Mockito.timeout(5_000).atLeastOnce())
                .send(org.mockito.ArgumentMatchers.eq(OWNER), text.capture());
        assertThat(text.getAllValues())
                .anySatisfy(message -> assertThat(message).contains("sa fin prévue est passée"));
        // Une heure de plus et la quatrième réservation est à son tour signalée.
        endedHoursAgo(early, 25);
        assertThat(unfinished.alertDue()).isEqualTo(1);
    }

    @Test
    void s9_6_aRentalThatDidNotTakePlaceRefundsTheClientInFullWithoutCommission() throws Exception {
        policy("STRICTE", null, null);
        String reservation = paid(0);
        endedHoursAgo(reservation, 25);
        unfinished.alertDue();
        // Le motif est obligatoire.
        decide(reservation, "LOCATION_NON_TENUE", " ").andExpect(status().is4xxClientError());
        decide(reservation, "LOCATION_NON_TENUE", "Le véhicule n'a jamais été remis")
                .andExpect(status().isOk());
        // Même une politique stricte rend tout : la location n'a pas eu lieu.
        assertThat(count("SELECT sum(amount) FROM refunds")).isEqualTo(75_000);
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(count("SELECT count(*) FROM payouts")).isZero();
        assertThat(statusOf(reservation)).isEqualTo("ANNULEE_PARKING");
        assertThat(alerts()).isZero();
        // Les deux parties sont prévenues.
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RENTAL_UNFINISHED_DECIDED'"))
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    void rg21_aRentalThatTookPlaceReleasesTheFundsWithCommissionAtTheFrozenRate() throws Exception {
        String reservation = paid(0);
        endedHoursAgo(reservation, 25);
        unfinished.alertDue();
        decide(reservation, "LOCATION_TENUE", "Le client a rendu le véhicule en main propre")
                .andExpect(status().isOk());
        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
        assertThat(retained()).isEqualTo(7_500);
        assertThat(released()).isEqualTo(67_500);
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(alerts()).isZero();
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RENTAL_UNFINISHED_DECIDED'"))
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    void rg22_aDirectRentalThatTookPlaceCanStillBePaidAndOwesItsCommissionThenAnotherThatDidNotOwesNothing()
            throws Exception {
        String held = reserve("ESPECES", 0);
        String notHeld = reserve("ESPECES", 10);
        endedHoursAgo(held, 25, 1);
        endedHoursAgo(notHeld, 25, 2);
        unfinished.alertDue();

        decide(held, "LOCATION_TENUE", "Location effectuée").andExpect(status().isOk());
        assertThat(statusOf(held)).isEqualTo("TERMINEE");
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        // L'établissement saisit encore « Paiement reçu » : la commission est créée (10 % de 75 000).
        cash(token(OWNER), held, 75_000).andExpect(status().isOk());
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isEqualTo(7_500);

        decide(notHeld, "LOCATION_NON_TENUE", "Pas de location").andExpect(status().isOk());
        assertThat(statusOf(notHeld)).isEqualTo("ANNULEE_PARKING");
        assertThat(jdbc.sql("SELECT status FROM payments WHERE transaction_id = CAST(:id AS uuid)")
                        .param("id", notHeld)
                        .query(String.class)
                        .single())
                .isEqualTo("ANNULE");
        // Rien n'est dû de plus pour elle (RG-22).
        assertThat(count("SELECT count(*) FROM commissions")).isEqualTo(1);
    }

    @Test
    void rg22_inMixedModeTheDepositIsRefundedWhenTheRentalDidNotTakePlaceAndKeptWithCommissionWhenItDid()
            throws Exception {
        policy("SOUPLE", null, 20);
        String notHeld = reserve("MIXTE", 0);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), notHeld, "cle-fin-002"))));
        String held = reserve("MIXTE", 10);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), held, "cle-fin-003"))));
        endedHoursAgo(notHeld, 25, 1);
        endedHoursAgo(held, 25, 2);
        unfinished.alertDue();

        decide(notHeld, "LOCATION_NON_TENUE", "Pas de location").andExpect(status().isOk());
        assertThat(count("SELECT sum(amount) FROM refunds")).isEqualTo(15_000);
        assertThat(count("SELECT count(*) FROM commissions")).isZero();

        // RG-22 : le solde n'est pas encaissé, seul l'acompte de 15 000 compte : commission 10 % = 1 500 retenue
        // dessus, 13 500 reversés. La commission du solde naîtra de « Paiement reçu ».
        decide(held, "LOCATION_TENUE", "Location effectuée").andExpect(status().isOk());
        assertThat(retained()).isEqualTo(1_500);
        assertThat(released()).isEqualTo(13_500);
        assertThat(count("SELECT count(*) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isZero();
    }

    @Test
    void rg21_aMixedRentalJudgedHeldThenItsBalanceOf60000CollectedOwesATotalCommissionOf7500WithSixThousandDue()
            throws Exception {
        policy("SOUPLE", null, 20);
        String reservation = reserve("MIXTE", 0);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-fin-010"))));
        endedHoursAgo(reservation, 25, 1);
        unfinished.alertDue();
        decide(reservation, "LOCATION_TENUE", "Location effectuée").andExpect(status().isOk());
        // Acompte de 15 000 : commission 1 500 retenue dessus.
        assertThat(retained()).isEqualTo(1_500);

        cash(token(OWNER), reservation, 60_000).andExpect(status().isOk());
        // Commission totale 10 % de 75 000 = 7 500 : 1 500 déjà retenus, 6 000 dus par l'établissement.
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isEqualTo(6_000);
        assertThat(retained() + count("SELECT sum(amount) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isEqualTo(7_500);
        assertThat(released()).isEqualTo(13_500);
    }

    @Test
    void s8_5_aDirectRentalJudgedHeldAndNeverCollectedRaisesTheNotCollectedAlert() throws Exception {
        String reservation = reserve("ESPECES", 0);
        endedHoursAgo(reservation, 25, 1);
        unfinished.alertDue();
        decide(reservation, "LOCATION_TENUE", "Location effectuée").andExpect(status().isOk());
        // La décision lance le compte à rebours de 24 h de 8.5 ; rien n'est signalé avant.
        assertThat(count("SELECT count(*) FROM reservations WHERE uncollected_alert_at IS NOT NULL"))
                .isEqualTo(1);
        assertThat(followUp.alertUncollected()).isZero();
        jdbc.sql("UPDATE reservations SET uncollected_alert_at = now() - interval '1 minute'")
                .update();
        assertThat(followUp.alertUncollected()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'RENTAL_NOT_COLLECTED'"))
                .isEqualTo(1);
    }

    @Test
    void s9_6_afterTheEndTheClientCanNoLongerCancelAndIsToldToContactTheEstablishment() throws Exception {
        String reservation = paid(0);
        endedHoursAgo(reservation, 2);
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/cancellation-quote")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCEL_AFTER_END"));
        mvc.perform(post("/api/v1/me/reservations/" + reservation + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCEL_AFTER_END"));
        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
    }

    @Test
    void s9_6_theAlertClosesWhenTheEstablishmentDeclaresTheAbsenceOrCancelsInTheMeantime() throws Exception {
        policy("SOUPLE", null, null);
        String absent = paid(0);
        String cancelled = paid(10);
        endedHoursAgo(absent, 25, 1);
        endedHoursAgo(cancelled, 25, 2);
        jdbc.sql("UPDATE reservations SET no_show_at = now() - interval '1 hour'")
                .update();
        unfinished.alertDue();
        assertThat(alerts()).isEqualTo(2);

        action(token(OWNER), "/api/v1/owner/reservations/" + absent + "/no-show")
                .andExpect(status().isOk());
        assertThat(alerts()).isEqualTo(1);
        action(token(OWNER), "/api/v1/owner/reservations/" + cancelled + "/cancel")
                .andExpect(status().isOk());
        assertThat(alerts()).isZero();
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'RENTAL_UNFINISHED' AND resolved_at IS NULL"))
                .isZero();
    }

    @Test
    void sec_onlyAnAdministratorCanDecideAndOnlyOnAnOpenAlert() throws Exception {
        String reservation = paid(0);
        endedHoursAgo(reservation, 25);
        unfinished.alertDue();
        UUID alert = jdbc.sql("SELECT id FROM admin_alerts WHERE type = 'RENTAL_UNFINISHED'")
                .query(UUID.class)
                .single();
        for (String phone : new String[] {OWNER, CLIENT}) {
            mvc.perform(post("/api/v1/admin/alerts/" + alert + "/handle")
                            .header(HttpHeaders.AUTHORIZATION, token(phone))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"note\":\"x\",\"decision\":\"LOCATION_TENUE\"}"))
                    .andExpect(status().isForbidden());
        }
        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
    }
}
