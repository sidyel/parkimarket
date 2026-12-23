package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.MutableClock;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.spot.application.SpotCancellationTerms;
import sn.parkimarket.spot.application.SpotSubscriptionService;

/**
 * F-CLI-41, F-CLI-42, RG-21, RG-22 : annulation d'une place par le client. À l'heure et au jour : 100 % jusqu'au début.
 * Au mois (renouvellements compris) : barème SOUPLE des réglages (100 % jusqu'à 24 h avant, puis 50 %), figé sur la
 * réservation ; la commission suit le montant non remboursé ; le montant est recalculé côté serveur.
 *
 * <p>Place à 500 FCFA/h, 4 000 FCFA/jour, 60 000 FCFA/mois ; commission « place » de 10 %.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SpotCancellationIT extends MoneyIT {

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
    private SpotSubscriptionService subscriptions;

    @Autowired
    private SpotCancellationTerms terms;

    String spot;

    @BeforeEach
    void aSpot() throws Exception {
        clock.advance(Duration.between(clock.instant(), Instant.now()));
        verifyIdentity();
        spot = json.readTree(mvc.perform(
                                post("/api/v1/owner/parkings/" + parking + "/spots")
                                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"number\":\"A1\",\"type\":\"COUVERTE\",\"size\":\"VOITURE\",\"pricePerHour\":500,\"pricePerDay\":4000,\"pricePerMonth\":60000}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
    }

    /** Début dans ce nombre d'heures, à l'heure de Dakar, d'après l'horloge de l'application. */
    private LocalDateTime startsIn(long hours) {
        return LocalDateTime.ofInstant(clock.instant().plus(Duration.ofHours(hours)), BusinessTime.ZONE)
                .withSecond(0)
                .withNano(0);
    }

    private String book(String unit, int quantity, long hoursAhead, String mode) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("spotId", spot);
        body.put("unit", unit);
        body.put("quantity", quantity);
        body.put("start", startsIn(hoursAhead).toString());
        body.put("plateNumber", "dk-123-ab");
        if (mode != null) {
            body.put("paymentMode", mode);
        }
        return json.readTree(mvc.perform(post("/api/v1/me/spot-bookings")
                                .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(body)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
    }

    private String pay(String bookingId) throws Exception {
        String reference = json.readTree(mvc.perform(post("/api/v1/me/payments/initiate")
                                .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                                .header("Idempotency-Key", "cle-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of(
                                        "reservationId", bookingId, "channel", "WAVE", "transactionType", "PLACE"))))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("reference")
                .asString();
        webhook(gateway.succeed(providerRef(reference)));
        return reference;
    }

    private ResultActions quote(String id) throws Exception {
        return mvc.perform(get("/api/v1/me/spot-bookings/" + id + "/cancel-quote")
                .header(HttpHeaders.AUTHORIZATION, token(CLIENT)));
    }

    private ResultActions cancel(String id, long expected) throws Exception {
        return mvc.perform(post("/api/v1/me/spot-bookings/" + id + "/cancel")
                .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"expectedRefundAmount\":" + expected + "}"));
    }

    private String bookingStatus(String id) {
        return jdbc.sql("SELECT status FROM spot_bookings WHERE id = :id")
                .param("id", UUID.fromString(id))
                .query(String.class)
                .single();
    }

    private long retained() {
        return count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'RETENUE'");
    }

    private long paidOut() {
        return count("SELECT coalesce(sum(amount), 0) FROM payouts");
    }

    private long refunded() {
        return count("SELECT coalesce(sum(amount), 0) FROM refunds");
    }

    // ---- Barème au mois -------------------------------------------------------------------------------------

    @Test
    void fCli41_aMonthCancelledMoreThan24HoursBeforeTheStartIsRefundedInFull() throws Exception {
        String id = book("MOIS", 1, 72, null);
        pay(id);
        quote(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refundPercent").value(100))
                .andExpect(jsonPath("$.refundAmount").value(60_000))
                .andExpect(jsonPath("$.keptAmount").value(0));
        cancel(id, 60_000)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANNULEE_CLIENT"));
        assertThat(refunded()).isEqualTo(60_000);
        // RG-21 : rien n'est gardé, donc ni commission ni reversement.
        assertThat(retained()).isZero();
        assertThat(paidOut()).isZero();
    }

    @Test
    void rg21_aMonthCancelledWithin24HoursKeepsHalfAndTheCommissionFollowsWhatIsKept() throws Exception {
        String id = book("MOIS", 1, 10, null);
        pay(id);
        quote(id)
                .andExpect(jsonPath("$.refundPercent").value(50))
                .andExpect(jsonPath("$.refundAmount").value(30_000))
                .andExpect(jsonPath("$.keptAmount").value(30_000));
        cancel(id, 30_000).andExpect(status().isOk());
        assertThat(refunded()).isEqualTo(30_000);
        // 30 000 gardés : commission de 10 % = 3 000 sur cette part, 27 000 reversés (et non 6 000 / 54 000).
        assertThat(retained()).isEqualTo(3_000);
        assertThat(paidOut()).isEqualTo(27_000);
        assertThat(jdbc.sql("SELECT status FROM payments").query(String.class).single())
                .isEqualTo("PARTIELLEMENT_REMBOURSE");
    }

    @Test
    void fCli42_aSubscriptionMonthAndItsRenewalFollowTheMonthlyScale() throws Exception {
        mvc.perform(post("/api/v1/me/spot-subscriptions")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"spotId\":\"" + spot + "\",\"start\":\"" + startsIn(10)
                                + "\",\"plateNumber\":\"DK-1-A\"}"))
                .andExpect(status().isCreated());
        String first =
                jdbc.sql("SELECT id FROM spot_bookings").query(String.class).single();
        pay(first);
        quote(first).andExpect(jsonPath("$.refundPercent").value(50));

        // Le renouvellement porte le même barème, figé lui aussi.
        jdbc.sql("UPDATE spot_bookings SET start_at = now() - interval '28 days', end_at = now() + interval '2 days'")
                .update();
        assertThat(subscriptions.renewDue()).isEqualTo(1);
        String renewal = jdbc.sql("SELECT id FROM spot_bookings WHERE status = 'EN_ATTENTE_PAIEMENT'")
                .query(String.class)
                .single();
        assertThat(jdbc.sql("SELECT cancellation_window_hours || ' ' || cancellation_before_percent || ' '"
                                + " || cancellation_after_percent FROM spot_bookings WHERE id = :id")
                        .param("id", UUID.fromString(renewal))
                        .query(String.class)
                        .single())
                .isEqualTo("24 100 50");
    }

    @Test
    void fCli41_theTermsAreFrozenOnTheBookingAndASettingChangeDoesNotTouchIt() throws Exception {
        String id = book("MOIS", 1, 10, null);
        pay(id);
        jdbc.sql("UPDATE settings SET value = '0' WHERE key = 'cancellation.souple.after_percent'")
                .update();
        try {
            quote(id).andExpect(jsonPath("$.refundPercent").value(50));
            assertThat(terms.current().afterPercent()).isZero(); // le réglage a bien changé
        } finally {
            jdbc.sql("UPDATE settings SET value = '50' WHERE key = 'cancellation.souple.after_percent'")
                    .update();
        }
    }

    @Test
    void fCli41_theMonthlyRuleShownBeforePaymentIsTheOneInTheSettings() throws Exception {
        mvc.perform(get("/api/v1/public/spots/cancellation-terms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.windowHours").value(24))
                .andExpect(jsonPath("$.beforePercent").value(100))
                .andExpect(jsonPath("$.afterPercent").value(50));
    }

    // ---- Heure et jour : inchangé ----------------------------------------------------------------------------

    @Test
    void fCli41_anHourOrADayStaysRefundedInFullUntilTheStartEvenWithin24Hours() throws Exception {
        String hours = book("HEURE", 2, 3, null);
        pay(hours);
        quote(hours)
                .andExpect(jsonPath("$.refundPercent").value(100))
                .andExpect(jsonPath("$.refundAmount").value(1_000));
        cancel(hours, 1_000).andExpect(status().isOk());
        String day = book("JOUR", 1, 5, null);
        pay(day);
        cancel(day, 4_000).andExpect(status().isOk());
        assertThat(refunded()).isEqualTo(5_000);
        assertThat(retained()).isZero();
        assertThat(paidOut()).isZero();
    }

    // ---- RG-22, mode mixte, pas encore payé ------------------------------------------------------------------

    @Test
    void rg22_aDirectMonthNotCollectedOwesNothingAndCreatesNoCommission() throws Exception {
        String id = book("MOIS", 1, 10, "ESPECES");
        assertThat(bookingStatus(id)).isEqualTo("CONFIRMEE");
        quote(id)
                .andExpect(jsonPath("$.refundAmount").value(0))
                .andExpect(jsonPath("$.keptAmount").value(0));
        cancel(id, 0).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("ANNULEE_CLIENT"));
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(paidOut()).isZero();
        assertThat(refunded()).isZero();
        assertThat(jdbc.sql("SELECT status FROM payments").query(String.class).list())
                .allMatch(state -> !state.equals("ENCAISSE"));
    }

    @Test
    void rg21_inMixedModeTheScaleAppliesToTheDepositPaidOnline() throws Exception {
        mvc.perform(put("/api/v1/owner/parkings/" + parking + "/rental-policy")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"autoConfirm\":true,\"directDepositPercent\":30}"))
                .andExpect(status().isOk());
        String id = book("MOIS", 1, 10, "MIXTE");
        // Acompte de 30 % de 60 000 = 18 000 en ligne ; le solde se paierait sur place.
        assertThat(jdbc.sql("SELECT online_amount FROM spot_bookings")
                        .query(Long.class)
                        .single())
                .isEqualTo(18_000L);
        pay(id);
        quote(id)
                .andExpect(jsonPath("$.refundPercent").value(50))
                .andExpect(jsonPath("$.refundAmount").value(9_000))
                .andExpect(jsonPath("$.keptAmount").value(9_000));
        cancel(id, 9_000).andExpect(status().isOk());
        assertThat(refunded()).isEqualTo(9_000);
        // Commission de 10 % sur les 9 000 gardés ; le solde jamais encaissé ne doit rien (RG-22).
        assertThat(retained()).isEqualTo(900);
        assertThat(paidOut()).isEqualTo(8_100);
        assertThat(count("SELECT count(*) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isZero();
    }

    @Test
    void fCli41_aMonthNotPaidYetIsCancelledWithoutFeeAndItsPaymentIsDropped() throws Exception {
        String id = book("MOIS", 1, 10, null);
        assertThat(bookingStatus(id)).isEqualTo("EN_ATTENTE_PAIEMENT");
        // Un paiement commencé mais pas abouti est annulé avec la réservation.
        mvc.perform(post("/api/v1/me/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .header("Idempotency-Key", "cle-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                Map.of("reservationId", id, "channel", "WAVE", "transactionType", "PLACE"))))
                .andExpect(status().isOk());
        quote(id)
                .andExpect(jsonPath("$.refundPercent").value(100))
                .andExpect(jsonPath("$.refundAmount").value(0));
        cancel(id, 0).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT status FROM payments").query(String.class).single())
                .isEqualTo("ANNULE");
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(refunded()).isZero();
    }

    // ---- Le serveur recalcule toujours ------------------------------------------------------------------------

    @Test
    void fCli41_ifTheRefundChangedSinceTheScreenWasShownTheCancellationIsRefusedWithoutCancelling() throws Exception {
        String id = book("MOIS", 1, 30, null);
        pay(id);
        quote(id).andExpect(jsonPath("$.refundAmount").value(60_000));

        // Le temps passe : à 20 h du début, le barème « après » s'applique.
        clock.advance(Duration.ofHours(10));
        cancel(id, 60_000)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_CHANGED"));
        assertThat(bookingStatus(id)).isEqualTo("CONFIRMEE");
        assertThat(refunded()).isZero();

        // Le client voit le nouveau montant, puis confirme celui-là.
        quote(id).andExpect(jsonPath("$.refundAmount").value(30_000));
        cancel(id, 30_000).andExpect(status().isOk());
        assertThat(refunded()).isEqualTo(30_000);
        assertThat(retained()).isEqualTo(3_000);
    }

    @Test
    void fCli41_aClientCannotForceAnAmountTheServerDoesNotOwe() throws Exception {
        String id = book("MOIS", 1, 10, null);
        pay(id);
        cancel(id, 60_000)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_CHANGED"));
        assertThat(bookingStatus(id)).isEqualTo("CONFIRMEE");
    }

    @Test
    void fCli41_theExpectedAmountIsRequired() throws Exception {
        String id = book("MOIS", 1, 10, null);
        mvc.perform(post("/api/v1/me/spot-bookings/" + id + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
        assertThat(bookingStatus(id)).isEqualTo("EN_ATTENTE_PAIEMENT");
    }

    @Test
    void sec_onlyTheClientOfTheBookingGetsAQuoteOrCancels() throws Exception {
        String id = book("MOIS", 1, 10, null);
        mvc.perform(get("/api/v1/me/spot-bookings/" + id + "/cancel-quote")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/me/spot-bookings/" + id + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedRefundAmount\":0}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void fCli41_aMonthAlreadyStartedCannotBeCancelled() throws Exception {
        String id = book("MOIS", 1, 2, null);
        pay(id);
        clock.advance(Duration.ofHours(3));
        quote(id).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CANCEL_TOO_LATE"));
        cancel(id, 30_000)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCEL_TOO_LATE"));
        assertThat(bookingStatus(id)).isEqualTo("CONFIRMEE");
    }
}
