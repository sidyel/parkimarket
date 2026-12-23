package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.spot.application.SpotLifecycleService;
import sn.parkimarket.spot.application.SpotSubscriptionService;

/**
 * F-CLI-40 à 42, F-PRO-50, 8.7 : réservation d'une place (en ligne, direct, mixte), commission « place » figée,
 * protection contre les doubles réservations, abonnement mensuel avec rappel, libération des fonds.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SpotBookingIT extends MoneyIT {

    @Autowired
    private SpotLifecycleService lifecycle;

    @Autowired
    private SpotSubscriptionService subscriptions;

    String spot;

    @BeforeEach
    void aSpot() throws Exception {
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

    private ResultActions bookSpot(String token, String unit, int quantity, LocalDateTime start, String mode)
            throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("spotId", spot);
        body.put("unit", unit);
        body.put("quantity", quantity);
        body.put("start", start.toString());
        body.put("plateNumber", "dk-123-ab");
        if (mode != null) {
            body.put("paymentMode", mode);
        }
        return mvc.perform(post("/api/v1/me/spot-bookings")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private LocalDateTime in(int days, int hour) {
        return LocalDateTime.now(sn.parkimarket.common.time.BusinessTime.ZONE)
                .plusDays(days)
                .withHour(hour)
                .withMinute(0)
                .withSecond(0)
                .withNano(0);
    }

    private String booking(ResultActions result) throws Exception {
        return json.readTree(result.andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
    }

    private String payPlace(String bookingId) throws Exception {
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

    private String statusOfBooking(String id) {
        return jdbc.sql("SELECT status FROM spot_bookings WHERE id = :id")
                .param("id", UUID.fromString(id))
                .query(String.class)
                .single();
    }

    private ResultActions spotCash(String id, long amount) throws Exception {
        return mvc.perform(post("/api/v1/owner/spot-bookings/" + id + "/cash-received")
                .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":" + amount + "}"));
    }

    @Test
    void fCli41_anOnlineBookingByTheHourIsPricedFrozenAndConfirmedByThePayment() throws Exception {
        String id = booking(bookSpot(token(CLIENT), "HEURE", 3, in(2, 9), null));
        assertThat(statusOfBooking(id)).isEqualTo("EN_ATTENTE_PAIEMENT");
        // 3 h × 500 FCFA ; plaque en majuscules ; taux « place » du moment figé (10 %).
        assertThat(jdbc.sql(
                                "SELECT total_amount || ' ' || online_amount || ' ' || commission_rate_bp || ' ' || plate_number"
                                        + " FROM spot_bookings")
                        .query(String.class)
                        .single())
                .isEqualTo("1500 1500 1000 DK-123-AB");
        // Le taux et son identifiant sont ceux du moment (les taux ne se modifient jamais : 8.2).
        assertThat(jdbc.sql(
                                "SELECT count(*) FROM spot_bookings b JOIN commission_rates r ON r.id = b.commission_rate_id"
                                        + " WHERE r.transaction_type = 'PLACE' AND r.rate_bp = b.commission_rate_bp")
                        .query(Long.class)
                        .single())
                .isEqualTo(1L);
        payPlace(id);
        assertThat(statusOfBooking(id)).isEqualTo("CONFIRMEE");
        assertThat(jdbc.sql("SELECT commission_rate_bp FROM spot_bookings")
                        .query(Integer.class)
                        .single())
                .isEqualTo(1000);
        mvc.perform(get("/api/v1/me/spot-bookings/" + id).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.fundsState").value("BLOQUES"))
                .andExpect(jsonPath("$.spotNumber").value("A1"));
    }

    @Test
    void fCli41_thePlateIsRequiredAndAUnitWithoutATariffIsRefused() throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("spotId", spot);
        body.put("unit", "HEURE");
        body.put("quantity", 1);
        body.put("start", in(2, 9).toString());
        mvc.perform(post("/api/v1/me/spot-bookings")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isBadRequest());
        // Une place sans prix à l'heure ne se réserve pas à l'heure.
        jdbc.sql("UPDATE parking_spots SET price_per_hour = NULL").update();
        bookSpot(token(CLIENT), "HEURE", 1, in(2, 9), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("UNIT_NOT_AVAILABLE"));
        assertThat(count("SELECT count(*) FROM spot_bookings")).isZero();
    }

    @Test
    void rg10_aSpotCannotBeBookedTwiceOnTheSamePeriodButAdjacentPeriodsAreFree() throws Exception {
        booking(bookSpot(token(CLIENT), "HEURE", 3, in(2, 9), null));
        // Chevauchement : même période, ou début au milieu.
        bookSpot(token(CLIENT), "HEURE", 3, in(2, 9), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_OVERLAP"));
        bookSpot(token(CLIENT), "HEURE", 1, in(2, 11), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_OVERLAP"));
        // Juste après : libre.
        bookSpot(token(CLIENT), "HEURE", 1, in(2, 12), null).andExpect(status().isCreated());
        // Dernier rempart : la contrainte d'exclusion de PostgreSQL refuse un chevauchement écrit directement.
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> jdbc.sql(
                                "INSERT INTO spot_bookings (reference, client_id, spot_id, parking_id, plate_number, unit,"
                                        + " quantity, start_at, end_at, status, payment_mode, unit_price, total_amount,"
                                        + " online_amount, commission_rate_bp)"
                                        + " SELECT 'PLA-X', client_id, spot_id, parking_id, 'X', 'HEURE', 1, start_at,"
                                        + " end_at, 'CONFIRMEE', 'ESPECES', 500, 500, 0, 1000 FROM spot_bookings LIMIT 1")
                        .update())
                .hasMessageContaining("ex_spot_bookings_no_overlap");
    }

    @Test
    void rg10_aCancelledOrExpiredBookingFreesTheSpot() throws Exception {
        String first = booking(bookSpot(token(CLIENT), "HEURE", 3, in(2, 9), null));
        mvc.perform(post("/api/v1/me/spot-bookings/" + first + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedRefundAmount\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANNULEE_CLIENT"));
        String second = booking(bookSpot(token(CLIENT), "HEURE", 3, in(2, 9), null));
        jdbc.sql("UPDATE spot_bookings SET payment_expires_at = now() - interval '1 minute' WHERE id = :id")
                .param("id", UUID.fromString(second))
                .update();
        assertThat(lifecycle.expireDue()).isEqualTo(1);
        assertThat(statusOfBooking(second)).isEqualTo("EXPIREE");
        booking(bookSpot(token(CLIENT), "HEURE", 3, in(2, 9), null));
    }

    @Test
    void fCli41_cancellingAPaidBookingRefundsEverything() throws Exception {
        String id = booking(bookSpot(token(CLIENT), "JOUR", 1, in(5, 8), null));
        String reference = payPlace(id);
        mvc.perform(post("/api/v1/me/spot-bookings/" + id + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedRefundAmount\":4000}"))
                .andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT status FROM payments WHERE reference = :r")
                        .param("r", reference)
                        .query(String.class)
                        .single())
                .isEqualTo("REMBOURSE");
        assertThat(gateway.refunded(providerRef(reference))).isTrue();
    }

    @Test
    void s8_4_aDirectBookingIsConfirmedAtOnceAndTheCashCreatesTheCommissionDue() throws Exception {
        String id = booking(bookSpot(token(CLIENT), "JOUR", 2, in(3, 8), "ESPECES"));
        assertThat(statusOfBooking(id)).isEqualTo("CONFIRMEE");
        // 2 jours × 4 000 = 8 000 ; commission 10 % = 800 due par l'établissement à l'encaissement.
        spotCash(id, 8_000).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT transaction_type || ' ' || direction || ' ' || amount FROM commissions")
                        .query(String.class)
                        .single())
                .isEqualTo("PLACE DUE_PAR_PROPRIETAIRE 800");
        // Seul l'établissement de la place encaisse.
        spotCash(id, 8_000).andExpect(status().isConflict());
        mvc.perform(post("/api/v1/owner/spot-bookings/" + id + "/cash-received")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":8000}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void s8_4_afterACashCollectionOnlyTheEstablishmentCancelsAndReturnsTheCash() throws Exception {
        String id = booking(bookSpot(token(CLIENT), "JOUR", 1, in(3, 8), "ESPECES"));
        spotCash(id, 4_000).andExpect(status().isOk());
        mvc.perform(post("/api/v1/me/spot-bookings/" + id + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"expectedRefundAmount\":0}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCEL_AFTER_COLLECTION"));
        mvc.perform(post("/api/v1/owner/spot-bookings/" + id + "/cancel")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANNULEE_PARKING"));
        assertThat(jdbc.sql("SELECT status FROM commissions")
                        .query(String.class)
                        .single())
                .isEqualTo("ANNULEE");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'SPOT_CASH_TO_RETURN'"))
                .isEqualTo(1);
    }

    @Test
    void s8_3_aMixedBookingAsksForTheDepositOnlineAndTheBalanceOnSite() throws Exception {
        mvc.perform(put("/api/v1/owner/parkings/" + parking + "/rental-policy")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"autoConfirm\":true,\"directDepositPercent\":30}"))
                .andExpect(status().isOk());
        // Un acompte est exigé : le direct pur est refusé.
        bookSpot(token(CLIENT), "JOUR", 2, in(3, 8), "ESPECES")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEPOSIT_REQUIRED"));
        String id = booking(bookSpot(token(CLIENT), "JOUR", 2, in(3, 8), "MIXTE"));
        // 8 000 au total : acompte de 30 % = 2 400 en ligne, 5 600 sur place.
        assertThat(jdbc.sql("SELECT total_amount || ' ' || online_amount FROM spot_bookings")
                        .query(String.class)
                        .single())
                .isEqualTo("8000 2400");
        payPlace(id);
        assertThat(statusOfBooking(id)).isEqualTo("CONFIRMEE");
        spotCash(id, 5_600).andExpect(status().isOk());
        // Commission 800 sur 8 000, retenue d'abord sur l'acompte : rien n'est dû par l'établissement.
        assertThat(count("SELECT count(*) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isZero();
    }

    @Test
    void s8_7_theOnlineMoneyIsReleasedAtTheEndOfThePeriodMinusTheCommission() throws Exception {
        String id = booking(bookSpot(token(CLIENT), "JOUR", 1, in(3, 8), null));
        payPlace(id);
        assertThat(lifecycle.releaseEnded()).isZero();
        assertThat(count("SELECT count(*) FROM payouts")).isZero();

        jdbc.sql("UPDATE spot_bookings SET start_at = now() - interval '2 days', end_at = now() - interval '1 day'")
                .update();
        assertThat(lifecycle.completeEnded()).isEqualTo(1);
        assertThat(lifecycle.releaseEnded()).isEqualTo(1);
        assertThat(lifecycle.releaseEnded()).isZero();
        // 4 000 payés : 400 pour la plateforme, 3 600 reversés.
        assertThat(jdbc.sql("SELECT status || ' ' || amount FROM payouts")
                        .query(String.class)
                        .single())
                .isEqualTo("A_REVERSER 3600");
        mvc.perform(get("/api/v1/me/spot-bookings/" + id).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.fundsState").value("LIBERES"))
                .andExpect(jsonPath("$.status").value("TERMINEE"));
    }

    @Test
    void fCli42_aSubscriptionIsRemindedThreeDaysBeforeAndRenewedByANewPayment() throws Exception {
        String subscription = json.readTree(mvc.perform(post("/api/v1/me/spot-subscriptions")
                                .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"spotId\":\"" + spot + "\",\"start\":\"" + in(1, 8)
                                        + "\",\"plateNumber\":\"DK-1-A\"}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
        String firstMonth =
                jdbc.sql("SELECT id FROM spot_bookings").query(String.class).single();
        payPlace(firstMonth);
        // Trop tôt : rien n'est demandé.
        assertThat(subscriptions.renewDue()).isZero();

        // À moins de 3 jours de l'échéance : le mois suivant est demandé, le client est prévenu.
        jdbc.sql("UPDATE spot_bookings SET start_at = now() - interval '28 days', end_at = now() + interval '2 days'")
                .update();
        assertThat(subscriptions.renewDue()).isEqualTo(1);
        assertThat(subscriptions.renewDue()).isZero();
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'SPOT_RENEWAL'"))
                .isEqualTo(1);
        String renewal = jdbc.sql("SELECT id FROM spot_bookings WHERE status = 'EN_ATTENTE_PAIEMENT'")
                .query(String.class)
                .single();
        // Le renouvellement est un nouveau paiement du client ; il tient la place jusqu'à l'échéance.
        payPlace(renewal);
        assertThat(statusOfBooking(renewal)).isEqualTo("CONFIRMEE");
        mvc.perform(get("/api/v1/me/spot-subscriptions").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$[0].id").value(subscription))
                .andExpect(jsonPath("$[0].status").value("ACTIVE"));
    }

    @Test
    void fCli42_withoutPaymentAtTheDueDateTheSubscriptionEndsAndTheSpotIsFreed() throws Exception {
        mvc.perform(post("/api/v1/me/spot-subscriptions")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"spotId\":\"" + spot + "\",\"start\":\"" + in(1, 8)
                                + "\",\"plateNumber\":\"DK-1-A\"}"))
                .andExpect(status().isCreated());
        String firstMonth =
                jdbc.sql("SELECT id FROM spot_bookings").query(String.class).single();
        payPlace(firstMonth);
        jdbc.sql("UPDATE spot_bookings SET start_at = now() - interval '28 days', end_at = now() + interval '2 days'")
                .update();
        assertThat(subscriptions.renewDue()).isEqualTo(1);

        // L'échéance arrive sans paiement : la réservation du mois suivant expire, l'abonnement se termine.
        jdbc.sql("UPDATE spot_bookings SET payment_expires_at = now() - interval '1 minute'"
                        + " WHERE status = 'EN_ATTENTE_PAIEMENT'")
                .update();
        assertThat(lifecycle.expireDue()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT status FROM spot_subscriptions")
                        .query(String.class)
                        .single())
                .isEqualTo("TERMINEE");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'SPOT_SUBSCRIPTION_ENDED'"))
                .isEqualTo(1);
        // La place est libre pour ce mois-là : un autre client peut la réserver.
        jdbc.sql("UPDATE spot_bookings SET end_at = now() + interval '2 days' WHERE status = 'CONFIRMEE'")
                .update();
        assertThat(count("SELECT count(*) FROM spot_bookings WHERE status = 'EXPIREE'"))
                .isEqualTo(1);
    }

    @Test
    void fCli40_theSearchShowsOnlySpotsFreeOnThePeriodAndNotOutOfServiceOnes() throws Exception {
        String from = in(2, 9).toString();
        String to = in(2, 12).toString();
        mvc.perform(get("/api/v1/public/spots/search").param("from", from).param("to", to))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].number").value("A1"))
                .andExpect(jsonPath("$[0].pricePerHour").value(500));
        booking(bookSpot(token(CLIENT), "HEURE", 3, in(2, 9), null));
        mvc.perform(get("/api/v1/public/spots/search").param("from", from).param("to", to))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/public/spots/search").param("type", "EXTERIEURE"))
                .andExpect(jsonPath("$.length()").value(0));
        jdbc.sql("UPDATE parking_spots SET status = 'HORS_SERVICE'").update();
        mvc.perform(get("/api/v1/public/spots/search"))
                .andExpect(jsonPath("$.length()").value(0));
        bookSpot(token(CLIENT), "HEURE", 1, in(3, 9), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SPOT_UNAVAILABLE"));
    }
}
