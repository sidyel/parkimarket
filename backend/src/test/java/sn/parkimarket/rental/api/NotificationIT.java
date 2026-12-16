package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.rental.application.CommissionReminderService;
import sn.parkimarket.rental.application.ReservationExpiryService;
import sn.parkimarket.rental.application.ReservationReminderService;

/** 13.2, F-CLI-55 : centre de notifications, préférences, rappels de location et relance de commission. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class NotificationIT extends MoneyIT {

    @Autowired
    private ReservationReminderService reminders;

    @Autowired
    private CommissionReminderService commissionReminders;

    @Autowired
    private ReservationExpiryService expiry;

    private static final String MANAGER = "+221775920021";

    @AfterEach
    void removeManagers() {
        jdbc.sql("DELETE FROM parking_managers").update();
    }

    private String channelsOf(String type) {
        return channelsOf(type, CLIENT);
    }

    /** Les canaux des messages de ce type reçus par cette personne ; null si elle n'en a reçu aucun. */
    private String channelsOf(String type, String phone) {
        return jdbc.sql("SELECT coalesce(string_agg(channels, '|'), '-') FROM notifications WHERE type = :type"
                        + " AND user_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("type", type)
                .param("phone", phone)
                .query(String.class)
                .single();
    }

    private void manager(boolean active) {
        account(MANAGER, "MANAGER");
        jdbc.sql("INSERT INTO parking_managers (parking_id, phone, user_id, active, invitation_expires_at)"
                        + " VALUES (:parking, :phone, :user, :active, now() + interval '1 day')")
                .param("parking", parking)
                .param("phone", MANAGER)
                .param("user", id(MANAGER))
                .param("active", active)
                .update();
    }

    private void withEmails() {
        jdbc.sql("UPDATE users SET email = phone || '@example.sn', email_verified = true")
                .update();
    }

    @Test
    void s13_2_aReservationToConfirmIsAnnouncedToTheOwnerAndActiveManagersByAppAndSms() throws Exception {
        manager(true);
        withEmails();
        policy("SOUPLE", false, null);

        reserve("ESPECES", 0);

        assertThat(channelsOf("RESERVATION_TO_CONFIRM", OWNER)).isEqualTo("APP,SMS");
        assertThat(channelsOf("RESERVATION_TO_CONFIRM", MANAGER)).isEqualTo("APP,SMS");
        assertThat(channelsOf("RESERVATION_TO_CONFIRM", CLIENT)).isEqualTo("-");
        assertThat(channelsOf("RESERVATION_TO_CONFIRM", OTHER_OWNER)).isEqualTo("-");
    }

    @Test
    void s13_2_aRemovedManagerIsNotToldOfNewReservations() throws Exception {
        manager(false);
        policy("SOUPLE", false, null);

        reserve("ESPECES", 0);

        assertThat(channelsOf("RESERVATION_TO_CONFIRM", MANAGER)).isEqualTo("-");
    }

    @Test
    void s13_2_anOnlineReservationIsAnnouncedOnceAfterItsPaymentEvenIfTheWebhookComesTwice() throws Exception {
        policy("SOUPLE", false, null);
        String reservation = reserve("EN_LIGNE", 0);
        assertThat(channelsOf("RESERVATION_TO_CONFIRM", OWNER)).isEqualTo("-");

        var event = gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-double")));
        webhook(event);
        webhook(event);

        assertThat(channelsOf("RESERVATION_TO_CONFIRM", OWNER)).isEqualTo("APP,SMS");
    }

    @Test
    void s13_2_anAutomaticConfirmationIsAnnouncedToTheClientAndTheEstablishment() throws Exception {
        withEmails();
        policy("SOUPLE", true, null);

        reserve("ESPECES", 0);

        assertThat(channelsOf("RESERVATION_CONFIRMED", CLIENT)).isEqualTo("APP,SMS,EMAIL");
        assertThat(channelsOf("RESERVATION_CONFIRMED", OWNER)).isEqualTo("APP,SMS,EMAIL");
        assertThat(channelsOf("RESERVATION_TO_CONFIRM", OWNER)).isEqualTo("-");
    }

    @Test
    void s13_2_acceptedAndRefusedAreAlsoToldToTheEstablishment() throws Exception {
        policy("SOUPLE", false, null);
        String accepted = reserve("ESPECES", 0);
        String refused = reserve("ESPECES", 10);

        action(token(OWNER), "/api/v1/owner/reservations/" + accepted + "/accept")
                .andExpect(status().isOk());
        action(token(OWNER), "/api/v1/owner/reservations/" + refused + "/refuse")
                .andExpect(status().isOk());

        assertThat(channelsOf("RESERVATION_ACCEPTED", OWNER)).isEqualTo("APP,SMS");
        assertThat(channelsOf("RESERVATION_REFUSED", OWNER)).isEqualTo("APP,SMS");
    }

    @Test
    void s13_2_anExpiryWithoutAnswerIsToldToTheClientAndTheEstablishment() throws Exception {
        policy("SOUPLE", false, null);
        reserve("ESPECES", 0);
        jdbc.sql("UPDATE reservations SET confirmation_deadline = now() - interval '1 minute'")
                .update();

        assertThat(expiry.expireUnanswered()).isEqualTo(1);

        assertThat(channelsOf("RESERVATION_UNANSWERED", CLIENT)).isEqualTo("APP,SMS");
        assertThat(channelsOf("RESERVATION_UNANSWERED", OWNER)).isEqualTo("APP,SMS");
    }

    @Test
    void s13_2_anOnlinePaymentThenItsRefundAreToldToTheClientAndTheEstablishment() throws Exception {
        withEmails();
        policy("SOUPLE", true, null);
        String reservation = paid(0);

        assertThat(channelsOf("PAYMENT_RECEIVED", CLIENT)).isEqualTo("APP,EMAIL");
        assertThat(channelsOf("PAYMENT_RECEIVED", OWNER)).isEqualTo("APP,EMAIL");

        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/cancel")
                .andExpect(status().isOk());

        assertThat(channelsOf("RESERVATION_CANCELLED", OWNER)).isEqualTo("APP,SMS,EMAIL");
        assertThat(channelsOf("PAYMENT_REFUNDED", OWNER)).isEqualTo("APP,EMAIL");
        assertThat(count("SELECT count(*) FROM notifications WHERE type LIKE 'PAYMENT_%' AND user_id = '" + id(CLIENT)
                        + "' AND link NOT LIKE '/mes-reservations/%'"))
                .isZero();
    }

    @Test
    void f_cli55_theCenterListsMyNotificationsAndMarksThemRead() throws Exception {
        String reservation = reserve("EN_LIGNE", 0);
        action(token(CLIENT), "/api/v1/me/reservations/" + reservation + "/cancel")
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/me/notifications").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unread").value(1))
                .andExpect(jsonPath("$.items[0].type").value("RESERVATION_CANCELLED"))
                .andExpect(jsonPath("$.items[0].read").value(false));
        // Chacun ne voit que les siennes (SEC-03).
        mvc.perform(get("/api/v1/me/notifications").header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(jsonPath("$.unread").value(0));
        String id = jdbc.sql("SELECT id FROM notifications WHERE type = 'RESERVATION_CANCELLED' LIMIT 1")
                .query(String.class)
                .single();
        mvc.perform(post("/api/v1/me/notifications/" + id + "/read")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/me/notifications/read-all").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/me/notifications").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.unread").value(0));
    }

    @Test
    void s13_2_aChannelTurnedOffIsNotUsedButTheAppMessageStays() throws Exception {
        mvc.perform(get("/api/v1/me/notification-preferences").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.sms").value(true))
                .andExpect(jsonPath("$.email").value(true));
        String first = reserve("EN_LIGNE", 0);
        action(token(CLIENT), "/api/v1/me/reservations/" + first + "/cancel").andExpect(status().isOk());
        assertThat(channelsOf("RESERVATION_CANCELLED")).contains("SMS");

        mvc.perform(put("/api/v1/me/notification-preferences")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sms\":false,\"email\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sms").value(false));
        mvc.perform(put("/api/v1/me/notification-preferences")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":true}"))
                .andExpect(status().isBadRequest());
        jdbc.sql("DELETE FROM notifications").update();
        String second = reserve("EN_LIGNE", 10);
        action(token(CLIENT), "/api/v1/me/reservations/" + second + "/cancel").andExpect(status().isOk());
        assertThat(channelsOf("RESERVATION_CANCELLED")).startsWith("APP").doesNotContain("SMS");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RESERVATION_CANCELLED'"))
                .isEqualTo(2);
    }

    @Test
    void s13_2_theClientIsRemindedOnceBeforeTheStartAndOnceBeforeTheReturn() throws Exception {
        verifyIdentity();
        String reservation = paid(0);
        assertThat(reminders.remindStarts()).isZero();
        startsIn(reservation, 20);
        assertThat(reminders.remindStarts()).isEqualTo(1);
        assertThat(reminders.remindStarts()).isZero();
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RESERVATION_REMINDER'"))
                .isEqualTo(1);

        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/handover")
                .andExpect(status().isOk());
        assertThat(reminders.remindReturns()).isZero();
        jdbc.sql("UPDATE reservations SET start_at = now() - interval '1 hour',"
                        + " end_at = now() + interval '90 minutes'")
                .update();
        assertThat(reminders.remindReturns()).isEqualTo(1);
        assertThat(reminders.remindReturns()).isZero();
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RESERVATION_REMINDER'"))
                .isEqualTo(2);
    }

    @Test
    void s13_2_aCashCommissionStillDueAfterSevenDaysIsRemindedOnce() throws Exception {
        cash(token(OWNER), reserve("ESPECES", 0), 75_000).andExpect(status().isOk());
        assertThat(commissionReminders.remind()).isZero();
        jdbc.sql("UPDATE commissions SET created_at = now() - interval '8 days'")
                .update();
        assertThat(commissionReminders.remind()).isEqualTo(1);
        assertThat(commissionReminders.remind()).isZero();
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'COMMISSION_REMINDER'"))
                .isEqualTo(1);
    }
}
