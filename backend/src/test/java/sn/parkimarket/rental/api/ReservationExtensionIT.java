package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Map;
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
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.rental.application.ReservationExtensionService;

/** F-CLI-27 : prolongation d'une location en cours (jour 25 000, semaine 140 000, commission 10 %). */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReservationExtensionIT extends MoneyIT {

    @Autowired
    ReservationExtensionService extensions;

    @org.junit.jupiter.api.AfterEach
    void cleanExtras() {
        jdbc.sql("DELETE FROM maintenance_periods").update();
        jdbc.sql("DELETE FROM cash_blocks").update();
        jdbc.sql("UPDATE settings SET value = '200000' WHERE key = 'finance.cash_debt_max_amount'")
                .update();
    }

    @BeforeEach
    void tariff() {
        jdbc.sql("UPDATE rental_terms SET price_per_week = 140000, max_days = 30, min_days = 1")
                .update();
        // Le pourcentage de commission des essais (10 %) vient de la table des taux ; il est figé à la réservation.
    }

    /** Réservation de {@code days} jours, déjà en cours : commencée il y a 12 h, elle finit dans {@code days} jours moins 12 h. */
    private String rental(String mode, int days) throws Exception {
        String reservation;
        if (mode.equals("EN_LIGNE")) {
            reservation = reserveDays(mode, days);
            webhook(gateway.succeed(
                    providerRef(pay(token(CLIENT), reservation, "cle-" + java.util.UUID.randomUUID()))));
        } else {
            reservation = reserveDays(mode, days);
        }
        jdbc.sql(
                        "UPDATE reservations SET status = 'EN_COURS', start_at = now() - interval '12 hours',"
                                + " end_at = now() - interval '12 hours' + make_interval(days => :d) WHERE id = CAST(:id AS uuid)")
                .param("d", days)
                .param("id", reservation)
                .update();
        return reservation;
    }

    private String reserveDays(String mode, int days) throws Exception {
        String body = book(token(CLIENT), mode, 0, days)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("id").asString();
    }

    private LocalDateTime endPlus(String reservation, int extraDays) {
        OffsetDateTime end = jdbc.sql("SELECT end_at FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(OffsetDateTime.class)
                .single();
        return end.atZoneSameInstant(BusinessTime.ZONE).toLocalDateTime().plusDays(extraDays);
    }

    private ResultActions extend(String token, String reservation, LocalDateTime end, String path) throws Exception {
        return mvc.perform(post("/api/v1/me/reservations/" + reservation + path)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("end", end.toString()))));
    }

    private ResultActions quote(String reservation, int extraDays) throws Exception {
        return extend(token(CLIENT), reservation, endPlus(reservation, extraDays), "/extend/quote");
    }

    private ResultActions request(String reservation, int extraDays) throws Exception {
        return extend(token(CLIENT), reservation, endPlus(reservation, extraDays), "/extend");
    }

    private ResultActions answer(String reservation, String action) throws Exception {
        return action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/extension/" + action);
    }

    private String column(String reservation, String column) {
        return jdbc.sql("SELECT CAST(" + column + " AS text) FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(String.class)
                .single();
    }

    private String extensionStatus(String reservation) {
        return jdbc.sql("SELECT status FROM reservation_extensions WHERE reservation_id = CAST(:id AS uuid)"
                        + " ORDER BY created_at DESC LIMIT 1")
                .param("id", reservation)
                .query(String.class)
                .single();
    }

    // ----- le prix du supplément -----

    @Test
    void fCli27_threeDaysPlusTwoCost50000WithACommissionOf5000() throws Exception {
        String reservation = rental("EN_LIGNE", 3);

        quote(reservation, 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(5))
                .andExpect(jsonPath("$.supplement").value(50_000))
                .andExpect(jsonPath("$.commission").value(5_000));
        request(reservation, 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DEMANDEE"))
                .andExpect(jsonPath("$.supplement").value(50_000))
                .andExpect(jsonPath("$.commission").value(5_000))
                .andExpect(jsonPath("$.online").value(true));
    }

    @Test
    void fCli27_fiveDaysPlusTwoReachTheWeekAndCost15000WithACommissionOf1500() throws Exception {
        String reservation = rental("EN_LIGNE", 5);

        request(reservation, 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.days").value(7))
                .andExpect(jsonPath("$.supplement").value(15_000))
                .andExpect(jsonPath("$.commission").value(1_500));
    }

    @Test
    void fCli27_sixDaysPlusOneCostNothingBecauseTheWeekIsCheaper() throws Exception {
        String reservation = rental("EN_LIGNE", 6);
        long total = Long.parseLong(column(reservation, "total_amount"));

        request(reservation, 1)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.supplement").value(0))
                .andExpect(jsonPath("$.commission").value(0));
        // Rien à payer : valable dès l'acceptation, le prix ne change pas (jamais négatif).
        answer(reservation, "accept")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIQUEE"));
        assertThat(Long.parseLong(column(reservation, "total_amount"))).isEqualTo(total);
        assertThat(column(reservation, "days")).isEqualTo("7");
    }

    @Test
    void fCli27_theSupplementUsesThePricesFrozenOnTheReservationNotTodaysPrices() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        jdbc.sql("UPDATE rental_terms SET price_per_day = 40000, price_per_week = NULL")
                .update();

        quote(reservation, 2).andExpect(jsonPath("$.supplement").value(50_000));
    }

    // ----- en ligne : valable une fois payé -----

    @Test
    void fCli27_onlineTheExtensionOnlyCountsOncePaid() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        String oldEnd = column(reservation, "end_at");
        String before = column(reservation, "total_amount");
        request(reservation, 2).andExpect(status().isCreated());

        // Rien n'est bloqué avant la réponse.
        assertThat(column(reservation, "end_at")).isEqualTo(oldEnd);

        answer(reservation, "accept")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("A_PAYER"));
        // Bloqué pour le calendrier, mais sans changer ce que vaut la réservation.
        assertThat(column(reservation, "end_at")).isNotEqualTo(oldEnd);
        assertThat(column(reservation, "total_amount")).isEqualTo(before);

        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-ext-1"))));

        assertThat(extensionStatus(reservation)).isEqualTo("APPLIQUEE");
        assertThat(column(reservation, "days")).isEqualTo("5");
        assertThat(Long.parseLong(column(reservation, "total_amount"))).isEqualTo(Long.parseLong(before) + 50_000);
        assertThat(Long.parseLong(column(reservation, "online_amount"))).isEqualTo(Long.parseLong(before) + 50_000);
        assertThat(count("SELECT amount FROM payments WHERE transaction_id = CAST('" + reservation
                        + "' AS uuid) AND purpose = 'FRAIS_SUPPLEMENTAIRES'"))
                .isEqualTo(50_000);
    }

    @Test
    void fCli27_withoutPaymentInTimeTheOldEndDateComesBack() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        String oldEnd = column(reservation, "end_at");
        String before = column(reservation, "total_amount");
        request(reservation, 2).andExpect(status().isCreated());
        answer(reservation, "accept").andExpect(status().isOk());

        jdbc.sql("UPDATE reservation_extensions SET payment_expires_at = now() - interval '1 minute'")
                .update();
        assertThat(extensions.expireUnpaid()).isEqualTo(1);

        assertThat(extensionStatus(reservation)).isEqualTo("NON_PAYEE");
        assertThat(column(reservation, "end_at")).isEqualTo(oldEnd);
        assertThat(column(reservation, "total_amount")).isEqualTo(before);
        // Le véhicule est de nouveau libre après l'ancienne fin.
        assertThat(count("SELECT count(*) FROM reservations WHERE status = 'EN_COURS'"))
                .isEqualTo(1);
    }

    // ----- direct : payé à l'établissement -----

    @Test
    void fCli27_directTheSupplementIsPaidToTheEstablishmentAndTheCashDueGrows() throws Exception {
        String reservation = rental("ESPECES", 3);
        long due = count("SELECT amount FROM payments WHERE transaction_id = CAST('" + reservation
                + "' AS uuid) AND status = 'EN_ATTENTE_ESPECES'");
        request(reservation, 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.online").value(false))
                .andExpect(jsonPath("$.supplement").value(50_000));

        answer(reservation, "accept")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPLIQUEE"));

        assertThat(column(reservation, "days")).isEqualTo("5");
        assertThat(count("SELECT amount FROM payments WHERE transaction_id = CAST('" + reservation
                        + "' AS uuid) AND status = 'EN_ATTENTE_ESPECES'"))
                .isEqualTo(due + 50_000);
        assertThat(count("SELECT total_amount FROM reservations WHERE id = CAST('" + reservation + "' AS uuid)"))
                .isEqualTo(125_000);
    }

    @Test
    void fCli27_directWithTheCashAlreadyCollectedTheSupplementIsANewCollection() throws Exception {
        String reservation = rental("ESPECES", 3);
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        request(reservation, 2).andExpect(status().isCreated());

        answer(reservation, "accept").andExpect(status().isOk());

        assertThat(count("SELECT amount FROM payments WHERE transaction_id = CAST('" + reservation
                        + "' AS uuid) AND status = 'EN_ATTENTE_ESPECES'"))
                .isEqualTo(50_000);
        cash(token(OWNER), reservation, 50_000).andExpect(status().isOk());
        // Commission sur ce qui est reçu, au taux figé : 10 % de 75 000 puis de 50 000.
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM commissions")).isEqualTo(12_500);
    }

    @Test
    void fCli27_directWithCashBlockedTheSupplementIsPaidOnline() throws Exception {
        String reservation = rental("ESPECES", 3);
        // L'encaissement direct est coupé quand les commissions dues dépassent le seuil réglé.
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        jdbc.sql("UPDATE settings SET value = '1' WHERE key = 'finance.cash_debt_max_amount'")
                .update();

        request(reservation, 2)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.online").value(true));
        answer(reservation, "accept").andExpect(jsonPath("$.status").value("A_PAYER"));
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-ext-2"))));

        assertThat(extensionStatus(reservation)).isEqualTo("APPLIQUEE");
        assertThat(count("SELECT online_amount FROM reservations WHERE id = CAST('" + reservation + "' AS uuid)"))
                .isEqualTo(50_000);
        assertThat(count("SELECT total_amount FROM reservations WHERE id = CAST('" + reservation + "' AS uuid)"))
                .isEqualTo(125_000);
    }

    // ----- réponses et délais -----

    @Test
    void fCli27_aRefusalLeavesTheReservationUntouched() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        String oldEnd = column(reservation, "end_at");
        request(reservation, 2).andExpect(status().isCreated());

        answer(reservation, "refuse")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSEE"));

        assertThat(column(reservation, "end_at")).isEqualTo(oldEnd);
        // On peut redemander après un refus.
        request(reservation, 1).andExpect(status().isCreated());
    }

    @Test
    void fCli27_withoutAnAnswerTheRequestExpiresAfterTheDelay() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        request(reservation, 2).andExpect(status().isCreated());
        // Le délai est de 12 h ; la location finit dans plus de 12 h, donc c'est lui qui s'applique.
        long hours =
                count("SELECT round(extract(epoch FROM answer_by - created_at) / 3600) FROM reservation_extensions");
        assertThat(hours).isEqualTo(12);

        jdbc.sql("UPDATE reservation_extensions SET answer_by = now() - interval '1 minute'")
                .update();
        assertThat(extensions.expireUnanswered()).isEqualTo(1);

        assertThat(extensionStatus(reservation)).isEqualTo("EXPIREE");
        answer(reservation, "accept").andExpect(status().isNotFound());
    }

    @Test
    void fCli27_theAnswerIsDueBeforeTheEndOfTheRentalIfItComesFirst() throws Exception {
        String reservation = rental("EN_LIGNE", 1);
        // Fin dans 12 h : moins que le délai de 12 h plus l'instant de la demande.
        jdbc.sql("UPDATE reservations SET end_at = now() + interval '3 hours' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();

        request(reservation, 1).andExpect(status().isCreated());

        assertThat(count("SELECT CASE WHEN answer_by <= (SELECT end_at FROM reservations) THEN 1 ELSE 0 END"
                        + " FROM reservation_extensions"))
                .isEqualTo(1);
    }

    @Test
    void fCli27_onlyOneRequestAtATime() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        request(reservation, 1).andExpect(status().isCreated());

        request(reservation, 2)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ReservationExtensionService.ALREADY_PENDING));
        assertThat(count("SELECT count(*) FROM reservation_extensions")).isEqualTo(1);
    }

    @Test
    void fCli27_aVehicleTakenMeanwhileMakesTheAcceptanceFail() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        String oldEnd = column(reservation, "end_at");
        request(reservation, 2).andExpect(status().isCreated());
        // Une indisponibilité arrive entre la demande et la réponse : rien n'était bloqué.
        jdbc.sql("INSERT INTO maintenance_periods (vehicle_id, start_at, end_at, reason)"
                        + " SELECT vehicle_id, end_at + interval '1 day', end_at + interval '2 days', 'Révision'"
                        + " FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();

        answer(reservation, "accept")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_OVERLAP"));

        assertThat(column(reservation, "end_at")).isEqualTo(oldEnd);
        assertThat(extensionStatus(reservation)).isEqualTo("DEMANDEE");
    }

    @Test
    void fCli27_aRequestOnAnAlreadyTakenVehicleIsRefusedRightAway() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        jdbc.sql("INSERT INTO maintenance_periods (vehicle_id, start_at, end_at, reason)"
                        + " SELECT vehicle_id, end_at + interval '1 day', end_at + interval '2 days', 'Révision'"
                        + " FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();

        request(reservation, 2).andExpect(status().isConflict());
        assertThat(count("SELECT count(*) FROM reservation_extensions")).isZero();
    }

    // ----- conditions de la demande -----

    @Test
    void fCli27_onlyDuringTheRentalAndBeforeThePlannedEnd() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        jdbc.sql("UPDATE reservations SET status = 'CONFIRMEE' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        request(reservation, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ReservationExtensionService.NOT_ALLOWED));

        jdbc.sql("UPDATE reservations SET status = 'EN_COURS', start_at = now() - interval '5 days',"
                        + " end_at = now() - interval '1 hour' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        request(reservation, 1)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(ReservationExtensionService.NOT_ALLOWED));
    }

    @Test
    void fCli27_neverBeyondTheMaximumDurationOfTheListing() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        jdbc.sql("UPDATE rental_terms SET max_days = 4").update();

        request(reservation, 2).andExpect(status().isBadRequest());
        request(reservation, 1).andExpect(status().isCreated());
    }

    @Test
    void fCli27_theNewEndMustBeAfterThePlannedEnd() throws Exception {
        String reservation = rental("EN_LIGNE", 3);

        extend(token(CLIENT), reservation, endPlus(reservation, 0).minusHours(1), "/extend")
                .andExpect(status().isBadRequest());
    }

    @Test
    void sec03_onlyTheClientOfTheReservationAndTheStaffOfTheEstablishmentSeeTheExtension() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        request(reservation, 1).andExpect(status().isCreated());
        account("+221775920099", "CLIENT");

        extend(token("+221775920099"), reservation, endPlus(reservation, 2), "/extend")
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/extension")
                        .header(HttpHeaders.AUTHORIZATION, token("+221775920099")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/extension")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/owner/reservations/" + reservation + "/extension")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DEMANDEE"));
        // Un autre établissement ne peut ni voir ni répondre.
        mvc.perform(get("/api/v1/owner/reservations/" + reservation + "/extension")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().is4xxClientError());
        action(token(OTHER_OWNER), "/api/v1/owner/reservations/" + reservation + "/extension/accept")
                .andExpect(status().is4xxClientError());
        assertThat(extensionStatus(reservation)).isEqualTo("DEMANDEE");
    }

    // ----- suites de la prolongation -----

    @Test
    void fCli27_theAutomaticReleaseOfTheFundsFollowsTheNewEnd() throws Exception {
        String reservation = rental("EN_LIGNE", 3);
        jdbc.sql("UPDATE reservations SET auto_release_at = end_at + interval '48 hours' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        String before = column(reservation, "auto_release_at");
        request(reservation, 2).andExpect(status().isCreated());
        answer(reservation, "accept").andExpect(status().isOk());
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-ext-3"))));

        String after = column(reservation, "auto_release_at");
        assertThat(after).isNotEqualTo(before);
        assertThat(count("SELECT CASE WHEN auto_release_at = end_at + interval '48 hours' THEN 1 ELSE 0 END"
                        + " FROM reservations"))
                .isEqualTo(1);
        // Les rappels de fin repartent de la nouvelle date.
        assertThat(count("SELECT count(*) FROM reservations WHERE end_reminded_at IS NULL"))
                .isEqualTo(1);
    }
}
