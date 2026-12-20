package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.rental.application.CashFollowUpService;
import sn.parkimarket.rental.application.FundsReleaseService;
import sn.parkimarket.rental.application.ReservationExpiryService;

/**
 * Chaque compte à rebours enregistre son heure limite quand il démarre. Chaque test le démarre, change le réglage, puis
 * vérifie que l'heure n'a pas bougé et que la tâche ou le contrôle suit l'heure enregistrée.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReservationDeadlinesIT extends MoneyIT {

    private static final String[] KEYS = {
        "rental.confirmation_hours",
        "rental.no_show_delay_minutes",
        "payment.client_confirmation_hours",
        "payment.auto_release_hours",
        "payment.long_rental_days",
        "payment.long_rental_first_release_hours",
        "payment.long_rental_first_release_percent",
        "payment.uncollected_alert_hours"
    };

    @Autowired
    ReservationExpiryService expiry;

    @Autowired
    FundsReleaseService funds;

    @Autowired
    CashFollowUpService followUp;

    private final Map<String, String> initial = new HashMap<>();

    @BeforeEach
    void rememberSettings() {
        for (String key : KEYS) {
            initial.put(
                    key,
                    jdbc.sql("SELECT value FROM settings WHERE key = :k")
                            .param("k", key)
                            .query(String.class)
                            .single());
        }
    }

    @AfterEach
    void restoreSettings() {
        initial.forEach(this::setting);
    }

    private void setting(String key, String value) {
        jdbc.sql("UPDATE settings SET value = :v WHERE key = :k")
                .param("v", value)
                .param("k", key)
                .update();
    }

    private boolean holds(String condition) {
        return jdbc.sql("SELECT coalesce((" + condition + "), false) FROM reservations")
                .query(Boolean.class)
                .single();
    }

    private void move(String assignment) {
        jdbc.sql("UPDATE reservations SET " + assignment).update();
    }

    private ResultActions seenByClient(String id) throws Exception {
        return mvc.perform(get("/api/v1/me/reservations/" + id).header(HttpHeaders.AUTHORIZATION, token(CLIENT)));
    }

    private ResultActions seenByOwner() throws Exception {
        return mvc.perform(get("/api/v1/owner/parkings/" + parking + "/reservations")
                .header(HttpHeaders.AUTHORIZATION, token(OWNER)));
    }

    private ResultActions owner(String id, String gesture) throws Exception {
        return action(token(OWNER), "/api/v1/owner/reservations/" + id + "/" + gesture);
    }

    private String running(int days) throws Exception {
        String body = book(token(CLIENT), "EN_LIGNE", 0, days)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = json.readTree(body).get("id").asString();
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), id, "cle-delai-" + id))));
        verifyIdentity();
        checkIn(token(OWNER), id).andExpect(status().isOk());
        return id;
    }

    @Test
    void rg18_theEstablishmentKeepsTheAnswerDelayItWasGiven() throws Exception {
        policy(null, false, null);
        setting("rental.confirmation_hours", "24");
        String id = paid(0);
        setting("rental.confirmation_hours", "0");

        assertThat(holds("confirmation_deadline BETWEEN now() + interval '23 hours' AND now() + interval '25 hours'"))
                .isTrue();
        assertThat(expiry.expireUnanswered()).isZero();
        seenByClient(id).andExpect(jsonPath("$.deadlines.confirmation").exists());
        seenByOwner().andExpect(jsonPath("$[0].deadlines.confirmation").exists());

        move("confirmation_deadline = now() - interval '1 minute'");
        assertThat(expiry.expireUnanswered()).isEqualTo(1);
    }

    @Test
    void r8_4_theNoShowTimeIsTheOneRecordedAtConfirmation() throws Exception {
        policy(null, false, null);
        String id = paid(0);
        assertThat(holds("no_show_at IS NULL")).isTrue();
        setting("rental.no_show_delay_minutes", "90");
        owner(id, "accept").andExpect(status().isOk());
        assertThat(holds("no_show_at = start_at + interval '90 minutes'")).isTrue();

        setting("rental.no_show_delay_minutes", "0");
        move("start_at = now() - interval '10 minutes', no_show_at = now() + interval '80 minutes'");
        owner(id, "no-show")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TOO_EARLY"));
        seenByClient(id).andExpect(jsonPath("$.deadlines.noShow").exists());
        seenByOwner().andExpect(jsonPath("$[0].deadlines.noShow").exists());

        move("no_show_at = now() - interval '1 minute'");
        owner(id, "no-show").andExpect(status().isOk());
    }

    @Test
    void r8_4_aReservationConfirmedAtOnceGetsItsNoShowTimeToo() throws Exception {
        reserve("ESPECES", 0);
        assertThat(holds("status = 'CONFIRMEE' AND no_show_at = start_at + interval '120 minutes'"))
                .isTrue();
    }

    @Test
    void r8_4_theClientKeepsTheAnswerDelayHeWasGiven() throws Exception {
        setting("payment.client_confirmation_hours", "72");
        String id = reserve("ESPECES", 0);
        cash(token(OWNER), id, 75_000).andExpect(status().isOk());
        setting("payment.client_confirmation_hours", "0");

        assertThat(holds("client_confirmation_deadline"
                        + " BETWEEN now() + interval '71 hours' AND now() + interval '73 hours'"))
                .isTrue();
        assertThat(followUp.confirmSilentClients()).isZero();
        seenByClient(id).andExpect(jsonPath("$.deadlines.clientConfirmation").exists());
        seenByOwner().andExpect(jsonPath("$[0].deadlines.clientConfirmation").exists());

        move("client_confirmation_deadline = now() - interval '1 minute'");
        assertThat(followUp.confirmSilentClients()).isEqualTo(1);
        assertThat(holds("client_confirmation_deadline IS NULL")).isTrue();
    }

    @Test
    void r8_7_theAutomaticReleaseTimeIsTheOneRecordedAtHandover() throws Exception {
        setting("payment.auto_release_hours", "48");
        String id = running(3);
        setting("payment.auto_release_hours", "0");

        assertThat(holds("auto_release_at = end_at + interval '48 hours'")).isTrue();
        move("start_at = now() - interval '4 days', end_at = now() - interval '1 day'");
        assertThat(funds.releaseOverdue()).isZero();
        seenByClient(id).andExpect(jsonPath("$.deadlines.release").exists());
        seenByOwner().andExpect(jsonPath("$[0].deadlines.release").exists());

        move("auto_release_at = now() - interval '1 minute'");
        assertThat(funds.releaseOverdue()).isEqualTo(1);
    }

    @Test
    void r8_7_theThresholdOfALongRentalIsTheOneInForceAtHandover() throws Exception {
        setting("payment.long_rental_days", "2");
        running(3);
        setting("payment.long_rental_days", "30");
        assertThat(holds("first_release_at IS NOT NULL")).isTrue();
    }

    @Test
    void r8_7_loweringTheThresholdDoesNotMakeARunningRentalLong() throws Exception {
        setting("payment.long_rental_days", "7");
        running(3);
        setting("payment.long_rental_days", "1");
        move("handed_over_at = now() - interval '30 days'");
        assertThat(funds.releaseFirstHalves()).isZero();
        assertThat(count("SELECT count(*) FROM payouts")).isZero();
    }

    @Test
    void r8_7_theTimeOfTheFirstReleaseIsTheOneRecordedAtHandover() throws Exception {
        setting("payment.long_rental_days", "2");
        setting("payment.long_rental_first_release_hours", "24");
        String id = running(3);
        setting("payment.long_rental_first_release_hours", "0");

        assertThat(holds("first_release_at = handed_over_at + interval '24 hours'"))
                .isTrue();
        assertThat(funds.releaseFirstHalves()).isZero();
        seenByClient(id).andExpect(jsonPath("$.deadlines.firstRelease").exists());
        seenByOwner().andExpect(jsonPath("$[0].deadlines.firstRelease").exists());

        move("first_release_at = now() - interval '1 minute'");
        assertThat(funds.releaseFirstHalves()).isEqualTo(1);
    }

    @Test
    void r8_7_theShareOfTheFirstReleaseIsTheOneRecordedAtHandover() throws Exception {
        setting("payment.long_rental_days", "2");
        setting("payment.long_rental_first_release_percent", "20");
        running(3);
        setting("payment.long_rental_first_release_percent", "90");

        move("first_release_at = now() - interval '1 minute'");
        assertThat(funds.releaseFirstHalves()).isEqualTo(1);

        long paid = count("SELECT total_amount - service_fee FROM reservations");
        long commission = paid * count("SELECT commission_rate_bp FROM reservations") / 10_000;
        assertThat(count("SELECT sum(amount) FROM payouts")).isEqualTo((paid - commission) * 20 / 100);
    }

    @Test
    void r8_5_aRentalFinishedWithoutCashRaisesAnAlertAtTheRecordedTime() throws Exception {
        setting("payment.uncollected_alert_hours", "24");
        String id = reserve("ESPECES", 0);
        verifyIdentity();
        checkIn(token(OWNER), id).andExpect(status().isOk());
        giveBack(token(OWNER), id).andExpect(status().isOk());
        setting("payment.uncollected_alert_hours", "0");

        assertThat(holds("uncollected_alert_at BETWEEN now() + interval '23 hours' AND now() + interval '25 hours'"))
                .isTrue();
        assertThat(followUp.alertUncollected()).isZero();

        move("uncollected_alert_at = now() - interval '1 minute'");
        assertThat(followUp.alertUncollected()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'RENTAL_NOT_COLLECTED'"))
                .isEqualTo(1);
        assertThat(followUp.alertUncollected()).isZero();
    }

    @Test
    void r8_5_aRentalCollectedInTimeRaisesNothing() throws Exception {
        String id = reserve("ESPECES", 0);
        verifyIdentity();
        checkIn(token(OWNER), id).andExpect(status().isOk());
        cash(token(OWNER), id, 75_000).andExpect(status().isOk());
        giveBack(token(OWNER), id).andExpect(status().isOk());

        move("uncollected_alert_at = now() - interval '1 minute'");
        assertThat(followUp.alertUncollected()).isZero();
        assertThat(count("SELECT count(*) FROM admin_alerts")).isZero();
    }

    @Test
    void v41_existingReservationsReceiveTheTimeComputedWithTheCurrentSetting() throws Exception {
        setting("payment.auto_release_hours", "10");
        setting("payment.long_rental_days", "2");
        setting("payment.long_rental_first_release_hours", "5");
        setting("payment.long_rental_first_release_percent", "30");
        running(3);
        // Comme avant la V41 : aucune heure enregistrée.
        move("no_show_at = NULL, auto_release_at = NULL, first_release_at = NULL, first_release_percent = NULL");

        String migration = new ClassPathResource("db/migration/V41__reservation_deadlines.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        for (String statement :
                migration.substring(migration.indexOf("-- reprise")).split(";")) {
            if (!statement.isBlank()) {
                jdbc.sql(statement).update();
            }
        }

        assertThat(holds("auto_release_at = end_at + interval '10 hours'"
                        + " AND first_release_at = handed_over_at + interval '5 hours'"
                        + " AND first_release_percent = 30"))
                .isTrue();
    }
}
