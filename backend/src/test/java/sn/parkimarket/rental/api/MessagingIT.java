package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import sn.parkimarket.AsyncWork;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.image.TestImages;
import sn.parkimarket.messaging.application.MessagingService;
import sn.parkimarket.notification.application.SmsSender;
import tools.jackson.databind.JsonNode;

/** F-CLI-30, F-CLI-52, SEC-09, 13.2 : la messagerie entre un client et un établissement. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MessagingIT extends MoneyIT {

    private static final String MANAGER = "+221775920031";
    private static final String STRANGER = "+221775920032";
    private static final String NUMBER = "77 123 45 67";

    @Autowired
    private MessagingService messaging;

    @Autowired
    private ThreadPoolTaskExecutor applicationTaskExecutor;

    @MockitoBean
    private SmsSender sms;

    @BeforeEach
    void people() {
        account(MANAGER, "MANAGER");
        account(STRANGER, "CLIENT");
        jdbc.sql("INSERT INTO parking_managers (parking_id, phone, user_id, active, invitation_expires_at)"
                        + " VALUES (:parking, :phone, :user, true, now() + interval '1 day')")
                .param("parking", parking)
                .param("phone", MANAGER)
                .param("user", id(MANAGER))
                .update();
    }

    @AfterEach
    void clean() throws Exception {
        AsyncWork.awaitIdle(applicationTaskExecutor);
        jdbc.sql("DELETE FROM parking_managers").update();
    }

    // ----- gestes -----

    private String open(String token, Map<String, Object> body) throws Exception {
        String answer = mvc.perform(post("/api/v1/me/conversations")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(answer).get("id").asString();
    }

    private MockMultipartHttpServletRequestBuilder message(String path, String token, String body) {
        MockMultipartHttpServletRequestBuilder request = multipart(path).header(HttpHeaders.AUTHORIZATION, token);
        if (body != null) {
            request.param("body", body);
        }
        return request;
    }

    private JsonNode clientSends(String conversation, String text) throws Exception {
        return read(mvc.perform(message("/api/v1/me/conversations/" + conversation + "/messages", token(CLIENT), text)
                        .param("listingId", listing.toString()))
                .andExpect(status().isOk()));
    }

    private JsonNode staffSends(String phone, String conversation, String text) throws Exception {
        return read(mvc.perform(message(staffPath(conversation) + "/messages", token(phone), text))
                .andExpect(status().isOk()));
    }

    private String staffPath(String conversation) {
        return "/api/v1/owner/parkings/" + parking + "/conversations/" + conversation;
    }

    private JsonNode clientThread(String token, String conversation) throws Exception {
        return read(
                mvc.perform(get("/api/v1/me/conversations/" + conversation).header(HttpHeaders.AUTHORIZATION, token))
                        .andExpect(status().isOk()));
    }

    private JsonNode read(org.springframework.test.web.servlet.ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private String contact() throws Exception {
        return open(token(CLIENT), Map.of("listingId", listing));
    }

    private void ageMessages(int minutes) {
        jdbc.sql("UPDATE messages SET created_at = now() - make_interval(mins => :m)")
                .param("m", minutes)
                .update();
    }

    private void confirmedRental() throws Exception {
        String reservation = reserve("ESPECES", 0);
        jdbc.sql("UPDATE reservations SET status = 'CONFIRMEE' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
    }

    // ----- F-CLI-52 : conversation unique, contexte -----

    @Test
    void fCli52_contactingTwiceFromTwoListingsOrAReservationReopensTheSameConversation() throws Exception {
        String first = contact();
        String reservation = reserve("ESPECES", 0);

        assertThat(open(token(CLIENT), Map.of("reservationId", reservation))).isEqualTo(first);
        assertThat(count("SELECT count(*) FROM conversations")).isEqualTo(1);
    }

    @Test
    void fCli52_eachMessageKeepsTheListingItTalksAbout() throws Exception {
        String conversation = contact();

        JsonNode thread = clientSends(conversation, "Le véhicule est-il disponible ?");

        JsonNode sent = thread.get("messages").get(0);
        assertThat(sent.get("listing").get("id").asString()).isEqualTo(listing.toString());
        assertThat(sent.get("listing").get("title").asString()).contains("Hiace");
        assertThat(sent.get("mine").asBoolean()).isTrue();
    }

    @Test
    void fCli52_aMessageNeedsATextOrAnAttachment() throws Exception {
        String conversation = contact();

        mvc.perform(message("/api/v1/me/conversations/" + conversation + "/messages", token(CLIENT), "   "))
                .andExpect(status().isBadRequest());
    }

    @Test
    void fCli30_anEstablishmentCannotWriteToItself() throws Exception {
        mvc.perform(post("/api/v1/me/conversations")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("listingId", listing))))
                .andExpect(status().isConflict());
    }

    @Test
    void fCli52_theTeamAnswersAndEveryActiveMemberSeesTheSameConversation() throws Exception {
        String conversation = contact();
        clientSends(conversation, "Bonjour");

        JsonNode asManager = staffSends(MANAGER, conversation, "Bonjour, oui il est libre.");

        assertThat(asManager.get("messages")).hasSize(2);
        JsonNode asOwner =
                read(mvc.perform(get(staffPath(conversation)).header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                        .andExpect(status().isOk()));
        assertThat(asOwner.get("messages")).hasSize(2);
        assertThat(asOwner.get("messages").get(1).get("mine").asBoolean()).isTrue();
    }

    // ----- SEC-09 : XSS -----

    @Test
    void sec09_markupInAMessageIsNeverKept() throws Exception {
        String conversation = contact();

        JsonNode thread = clientSends(conversation, "<script>alert(1)</script>Bonjour <img src=x onerror=alert(2)>");

        assertThat(thread.get("messages").get(0).get("body").asString()).isEqualTo("alert(1)Bonjour");
        assertThat(jdbc.sql("SELECT body FROM messages").query(String.class).single())
                .doesNotContain("<")
                .doesNotContain(">");
    }

    // ----- SEC-03, SEC-06 : accès -----

    @Test
    void sec03_aStrangerOrAnotherEstablishmentCannotReadOrWrite() throws Exception {
        String conversation = contact();
        clientSends(conversation, "Bonjour");

        mvc.perform(get("/api/v1/me/conversations/" + conversation).header(HttpHeaders.AUTHORIZATION, token(STRANGER)))
                .andExpect(status().isNotFound());
        mvc.perform(message("/api/v1/me/conversations/" + conversation + "/messages", token(STRANGER), "Coucou"))
                .andExpect(status().isNotFound());
        mvc.perform(get(staffPath(conversation)).header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        assertThat(count("SELECT count(*) FROM messages")).isEqualTo(1);
    }

    @Test
    void sec03_aRemovedManagerLosesTheConversationsAtOnce() throws Exception {
        String conversation = contact();
        clientSends(conversation, "Bonjour");
        mvc.perform(get(staffPath(conversation)).header(HttpHeaders.AUTHORIZATION, token(MANAGER)))
                .andExpect(status().isOk());

        jdbc.sql("UPDATE parking_managers SET active = false").update();

        mvc.perform(get(staffPath(conversation)).header(HttpHeaders.AUTHORIZATION, token(MANAGER)))
                .andExpect(status().isNotFound());
    }

    @Test
    void sec06_anAttachmentIsPrivateToTheTwoSidesOfItsConversation() throws Exception {
        String conversation = contact();
        var photo = new MockMultipartFile("file", "x.png", "image/png", TestImages.png(40, 40));
        JsonNode thread =
                read(mvc.perform(message("/api/v1/me/conversations/" + conversation + "/messages", token(CLIENT), null)
                                .file(photo))
                        .andExpect(status().isOk()));
        String message = thread.get("messages").get(0).get("id").asString();
        assertThat(thread.get("messages").get(0).get("attachment").get("name").asString())
                .isEqualTo("piece-jointe.png");
        String mine = "/api/v1/me/conversations/" + conversation + "/messages/" + message + "/attachment";

        assertThat(mvc.perform(get(mine).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentType())
                .isEqualTo("image/png");
        mvc.perform(get(staffPath(conversation) + "/messages/" + message + "/attachment")
                        .header(HttpHeaders.AUTHORIZATION, token(MANAGER)))
                .andExpect(status().isOk());
        mvc.perform(get(mine).header(HttpHeaders.AUTHORIZATION, token(STRANGER)))
                .andExpect(status().isNotFound());
        mvc.perform(get(staffPath(conversation) + "/messages/" + message + "/attachment")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(get(mine)).andExpect(status().isUnauthorized());
    }

    @Test
    void sec06_aFileThatIsNotAnImageOrAPdfIsRefused() throws Exception {
        String conversation = contact();

        mvc.perform(message("/api/v1/me/conversations/" + conversation + "/messages", token(CLIENT), null)
                        .file(new MockMultipartFile("file", "x.png", "image/png", "<html></html>".getBytes())))
                .andExpect(status().is4xxClientError());
        assertThat(count("SELECT count(*) FROM messages")).isZero();
    }

    // ----- option C : coordonnées masquées -----

    @Test
    void optionC_phoneNumbersAndEmailsAreMaskedUntilARentalIsConfirmedAndTheOriginalIsKept() throws Exception {
        String conversation = contact();
        String text = "Appelez-moi au " + NUMBER + " ou écrivez à awa@example.sn";

        JsonNode thread = clientSends(conversation, text);

        assertThat(thread.get("contactsHidden").asBoolean()).isTrue();
        assertThat(thread.get("messages").get(0).get("body").asString())
                .contains("77 ••• •• ••", "••••@••••")
                .doesNotContain("123", "awa@example.sn");
        // L'établissement ne le voit pas non plus.
        assertThat(read(mvc.perform(get(staffPath(conversation)).header(HttpHeaders.AUTHORIZATION, token(OWNER))))
                        .get("messages")
                        .get(0)
                        .get("body")
                        .asString())
                .doesNotContain("123");
        // Le texte original reste en base, pour les litiges.
        assertThat(jdbc.sql("SELECT body FROM messages").query(String.class).single())
                .isEqualTo(text);
    }

    @Test
    void optionC_aConfirmedRentalShowsEverythingIncludingOldMessages() throws Exception {
        String conversation = contact();
        clientSends(conversation, "Mon numéro : " + NUMBER);

        confirmedRental();

        JsonNode thread = clientThread(token(CLIENT), conversation);
        assertThat(thread.get("contactsHidden").asBoolean()).isFalse();
        assertThat(thread.get("messages").get(0).get("body").asString()).contains(NUMBER);
    }

    @Test
    void optionC_aRentalThatIsNotConfirmedDoesNotOpenTheContacts() throws Exception {
        String conversation = contact();
        clientSends(conversation, "Mon numéro : " + NUMBER);
        String reservation = reserve("ESPECES", 0);
        jdbc.sql("UPDATE reservations SET status = 'EN_ATTENTE_CONFIRMATION' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();

        assertThat(clientThread(token(CLIENT), conversation)
                        .get("contactsHidden")
                        .asBoolean())
                .isTrue();
    }

    @Test
    void optionC_aRentalWithAnotherEstablishmentOpensNothingHere() throws Exception {
        String conversation = contact();
        clientSends(conversation, "Mon numéro : " + NUMBER);
        confirmedRental();
        UUID elsewhere = jdbc.sql("INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)"
                        + " SELECT :owner, type, 'Ailleurs', 'ailleurs', phone, city_id, 'VALIDE' FROM parkings"
                        + " WHERE id = :id RETURNING id")
                .param("owner", id(OTHER_OWNER))
                .param("id", parking)
                .query(UUID.class)
                .single();
        jdbc.sql("UPDATE reservations SET parking_id = :other")
                .param("other", elsewhere)
                .update();

        assertThat(clientThread(token(CLIENT), conversation)
                        .get("contactsHidden")
                        .asBoolean())
                .isTrue();
    }

    // ----- 13.2 : non-lus, alerte, SMS -----

    @Test
    void s13_2_unreadCountsFollowTheReadingOfEachSide() throws Exception {
        String conversation = contact();
        clientSends(conversation, "Un");
        clientSends(conversation, "Deux");

        JsonNode inbox = read(mvc.perform(get("/api/v1/owner/parkings/" + parking + "/conversations")
                .header(HttpHeaders.AUTHORIZATION, token(MANAGER))));
        assertThat(inbox.get("unread").asLong()).isEqualTo(2);
        assertThat(inbox.get("items").get(0).get("title").asString()).isEqualTo("Awa Diop");

        mvc.perform(get(staffPath(conversation)).header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk());

        assertThat(read(mvc.perform(get("/api/v1/owner/parkings/" + parking + "/conversations")
                                .header(HttpHeaders.AUTHORIZATION, token(MANAGER))))
                        .get("unread")
                        .asLong())
                .isZero();
    }

    @Test
    void s13_2_theFirstUnreadMessageOfASeriesIsAnnouncedInTheAppOnlyOnce() throws Exception {
        String conversation = contact();

        clientSends(conversation, "Un");
        clientSends(conversation, "Deux");

        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'NEW_MESSAGE'"
                        + " AND user_id IN (SELECT id FROM users WHERE phone IN ('" + OWNER + "', '" + MANAGER + "'))"))
                .isEqualTo(2);
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'NEW_MESSAGE' AND channels <> 'APP'"))
                .isZero();
        staffSends(OWNER, conversation, "Réponse");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'NEW_MESSAGE'"
                        + " AND user_id = (SELECT id FROM users WHERE phone = '" + CLIENT + "')"))
                .isEqualTo(1);
    }

    @Test
    void s13_2_aSmsGoesAfterOneHourUnreadAndOnlyOncePerSeries() throws Exception {
        String conversation = contact();
        staffSends(OWNER, conversation, "Bonjour");

        ageMessages(59);
        assertThat(messaging.sendDueSms()).isZero();
        verify(sms, after(300).never()).send(anyString(), anyString());

        ageMessages(61);
        assertThat(messaging.sendDueSms()).isEqualTo(1);
        verify(sms, timeout(5000)).send(eq(CLIENT), anyString());

        staffSends(OWNER, conversation, "Toujours là ?");
        ageMessages(120);
        assertThat(messaging.sendDueSms()).isZero();
        AsyncWork.awaitIdle(applicationTaskExecutor);
        verify(sms, times(1)).send(eq(CLIENT), anyString());
    }

    @Test
    void s13_2_aReadMessageGetsNoSmsAndANewSeriesCanGetOne() throws Exception {
        String conversation = contact();
        staffSends(OWNER, conversation, "Bonjour");
        ageMessages(90);
        clientThread(token(CLIENT), conversation);
        assertThat(messaging.sendDueSms()).isZero();

        staffSends(OWNER, conversation, "Autre chose");
        ageMessages(90);
        assertThat(messaging.sendDueSms()).isEqualTo(1);
        verify(sms, timeout(5000)).send(eq(CLIENT), anyString());
    }

    @Test
    void s13_2_theSmsToTheEstablishmentReachesTheOwnerAndTheActiveManagersWithoutTheText() throws Exception {
        String conversation = contact();
        clientSends(conversation, "Texte confidentiel");
        ageMessages(61);

        assertThat(messaging.sendDueSms()).isEqualTo(1);

        verify(sms, timeout(5000))
                .send(eq(OWNER), org.mockito.ArgumentMatchers.argThat(text -> !text.contains("confidentiel")));
        verify(sms, timeout(5000)).send(eq(MANAGER), anyString());
        verify(sms, never()).send(eq(CLIENT), anyString());
    }

    @Test
    void s13_2_aClientWhoSwitchedSmsOffGetsNone() throws Exception {
        jdbc.sql("INSERT INTO notification_preferences (user_id, sms_enabled, email_enabled)"
                        + " SELECT id, false, true FROM users WHERE phone = :p")
                .param("p", CLIENT)
                .update();
        String conversation = contact();
        staffSends(OWNER, conversation, "Bonjour");
        ageMessages(90);

        messaging.sendDueSms();

        AsyncWork.awaitIdle(applicationTaskExecutor);
        verify(sms, never()).send(eq(CLIENT), anyString());
    }

    // ----- SEC-04 -----

    @Test
    void sec04_aSenderCannotFloodAConversation() throws Exception {
        String conversation = contact();
        jdbc.sql("UPDATE settings SET value = '2' WHERE key = 'messaging.max_per_minute'")
                .update();
        try {
            clientSends(conversation, "Un");
            clientSends(conversation, "Deux");
            mvc.perform(message("/api/v1/me/conversations/" + conversation + "/messages", token(CLIENT), "Trois"))
                    .andExpect(status().isTooManyRequests());
        } finally {
            jdbc.sql("UPDATE settings SET value = '20' WHERE key = 'messaging.max_per_minute'")
                    .update();
        }
    }
}
