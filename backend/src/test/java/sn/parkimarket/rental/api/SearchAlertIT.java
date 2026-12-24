package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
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
import sn.parkimarket.alert.application.SearchAlertService;

/**
 * F-CLI-17 : alertes de recherche. 10 par client, un seul message groupé par jour, application et e-mail prouvé,
 * lien pour arrêter l'alerte, jamais de SMS.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SearchAlertIT extends MoneyIT {

    @Autowired
    SearchAlertService alerts;

    @BeforeEach
    void atAnyHour() {
        setting("alerts.send_hour", "0");
    }

    @AfterEach
    void restore() {
        jdbc.sql("DELETE FROM search_alert_sends").update();
        jdbc.sql("DELETE FROM search_alerts").update();
        setting("alerts.send_hour", "8");
        setting("alerts.max_per_client", "10");
        setting("alerts.max_listed", "5");
    }

    private void setting(String key, String value) {
        jdbc.sql("UPDATE settings SET value = :v WHERE key = :k")
                .param("v", value)
                .param("k", key)
                .update();
    }

    private ResultActions create(String phone, String body) throws Exception {
        return mvc.perform(post("/api/v1/me/search-alerts")
                .header(HttpHeaders.AUTHORIZATION, token(phone))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String everything(String name) {
        return "{\"name\":\"" + name + "\",\"criteria\":{\"type\":\"LOCATION\"}}";
    }

    /** L'annonce est publiée il y a 1 jour, les alertes ont été vérifiées il y a 2 jours : elle est « nouvelle ». */
    private void aNewListing() {
        jdbc.sql("UPDATE listings SET published_at = now() - interval '1 day'").update();
        jdbc.sql("UPDATE search_alerts SET checked_at = now() - interval '2 days'")
                .update();
    }

    private long notices() {
        return count("SELECT count(*) FROM notifications WHERE type = 'SEARCH_ALERT'");
    }

    private void provenEmail() {
        jdbc.sql("UPDATE users SET email = 'awa.diop@example.sn', email_verified = true WHERE phone = :p")
                .param("p", CLIENT)
                .update();
    }

    @Test
    void fCli17_aClientCreatesListsAndDeletesItsAlerts() throws Exception {
        create(CLIENT, everything("Mes 4x4"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Mes 4x4"));
        // Le nom est facultatif : seul le type d'offre est toujours fixé.
        create(CLIENT, "{\"criteria\":{\"city\":\"dakar\",\"priceMax\":30000}}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.criteria.type").value("LOCATION"));

        String body = mvc.perform(get("/api/v1/me/search-alerts").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = json.readTree(body).get(0).get("id").asString();
        mvc.perform(delete("/api/v1/me/search-alerts/" + id).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM search_alerts")).isEqualTo(1);
    }

    @Test
    void fCli17_aClientHasTenAlertsAtMostAndTheLimitIsASetting() throws Exception {
        for (int i = 0; i < 10; i++) {
            create(CLIENT, everything("Alerte " + i)).andExpect(status().isCreated());
        }
        create(CLIENT, everything("Onzième"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALERT_LIMIT"));
        // Le plafond n'est pas dans le code : l'administrateur le règle ; un autre client a ses propres 10.
        create(OWNER, everything("Autre client")).andExpect(status().isCreated());
        setting("alerts.max_per_client", "11");
        create(CLIENT, everything("Onzième")).andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM search_alerts")).isEqualTo(12);
    }

    @Test
    void fCli17_onlyTheOwnerOfAnAlertDeletesIt() throws Exception {
        create(CLIENT, everything("À moi")).andExpect(status().isCreated());
        String id = jdbc.sql("SELECT CAST(id AS text) FROM search_alerts")
                .query(String.class)
                .single();
        mvc.perform(delete("/api/v1/me/search-alerts/" + id).header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/me/search-alerts/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/me/search-alerts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(everything("x")))
                .andExpect(status().isUnauthorized());
        assertThat(count("SELECT count(*) FROM search_alerts")).isEqualTo(1);
    }

    @Test
    void fCli17_aNewMatchingListingGivesOneMessageInTheAppAndByEmailWhenTheAddressIsProven() throws Exception {
        provenEmail();
        create(CLIENT, everything("Mes locations")).andExpect(status().isCreated());
        aNewListing();

        assertThat(alerts.sendDue()).isEqualTo(1);

        assertThat(notices()).isEqualTo(1);
        String channels = jdbc.sql("SELECT channels FROM notifications WHERE type = 'SEARCH_ALERT'")
                .query(String.class)
                .single();
        assertThat(channels).isEqualTo("APP,EMAIL");
        String body = jdbc.sql("SELECT body FROM notifications WHERE type = 'SEARCH_ALERT'")
                .query(String.class)
                .single();
        assertThat(body).contains("1 nouvelle(s) annonce(s)").contains("/vehicule/");
        // Le lien pour arrêter l'alerte est dans le message.
        String token = jdbc.sql("SELECT stop_token FROM search_alerts")
                .query(String.class)
                .single();
        assertThat(body).contains("Mes locations").contains("/alertes/arreter/" + token);
    }

    @Test
    void fCli17_withoutAProvenEmailTheMessageStaysInTheApp() throws Exception {
        jdbc.sql("UPDATE users SET email = 'awa.diop@example.sn', email_verified = false WHERE phone = :p")
                .param("p", CLIENT)
                .update();
        create(CLIENT, everything("Mes locations")).andExpect(status().isCreated());
        aNewListing();

        assertThat(alerts.sendDue()).isEqualTo(1);

        assertThat(jdbc.sql("SELECT channels FROM notifications WHERE type = 'SEARCH_ALERT'")
                        .query(String.class)
                        .single())
                .isEqualTo("APP");
    }

    @Test
    void fCli17_neverBySmsEvenWithAPhoneNumberAndSmsPreferred() throws Exception {
        provenEmail();
        create(CLIENT, everything("Mes locations")).andExpect(status().isCreated());
        aNewListing();
        alerts.sendDue();

        assertThat(jdbc.sql("SELECT channels FROM notifications WHERE type = 'SEARCH_ALERT'")
                        .query(String.class)
                        .single())
                .doesNotContain("SMS");
    }

    @Test
    void fCli17_severalAlertsGiveOneGroupedMessageAPerDay() throws Exception {
        provenEmail();
        create(CLIENT, everything("Première")).andExpect(status().isCreated());
        create(CLIENT, "{\"name\":\"Deuxième\",\"criteria\":{\"type\":\"LOCATION\",\"city\":\"dakar\"}}")
                .andExpect(status().isCreated());
        aNewListing();

        assertThat(alerts.sendDue()).isEqualTo(1);
        // Les deux alertes correspondent à la même annonce : elle n'est citée qu'une fois, avec un lien par alerte.
        assertThat(notices()).isEqualTo(1);
        String body = jdbc.sql("SELECT body FROM notifications WHERE type = 'SEARCH_ALERT'")
                .query(String.class)
                .single();
        assertThat(body).contains("1 nouvelle(s) annonce(s)").contains("Première");
        assertThat(count("SELECT count(*) FROM search_alerts WHERE checked_at > now() - interval '1 hour'"))
                .isEqualTo(2);

        // Rejouée le même jour : rien de plus, même avec une autre annonce arrivée entre-temps.
        jdbc.sql("UPDATE search_alerts SET checked_at = now() - interval '2 days'")
                .update();
        assertThat(alerts.sendDue()).isZero();
        assertThat(notices()).isEqualTo(1);

        // Le lendemain, un nouveau message peut partir.
        jdbc.sql("UPDATE search_alert_sends SET last_day = current_date - 1").update();
        jdbc.sql("UPDATE search_alerts SET checked_at = now() - interval '2 days'")
                .update();
        assertThat(alerts.sendDue()).isEqualTo(1);
        assertThat(notices()).isEqualTo(2);
    }

    @Test
    void fCli17_nothingNewMeansNoMessageAndTheDayStaysFree() throws Exception {
        create(CLIENT, everything("Mes locations")).andExpect(status().isCreated());
        // L'annonce date d'avant la dernière vérification : rien de nouveau.
        jdbc.sql("UPDATE listings SET published_at = now() - interval '3 days'").update();
        jdbc.sql("UPDATE search_alerts SET checked_at = now() - interval '2 days'")
                .update();
        assertThat(alerts.sendDue()).isZero();
        assertThat(notices()).isZero();
        assertThat(count("SELECT count(*) FROM search_alert_sends")).isZero();

        // Une annonce arrive plus tard dans la journée : elle part.
        jdbc.sql("UPDATE listings SET published_at = now() - interval '1 hour'").update();
        jdbc.sql("UPDATE search_alerts SET checked_at = now() - interval '2 hours'")
                .update();
        assertThat(alerts.sendDue()).isEqualTo(1);
    }

    @Test
    void fCli17_onlyListingsMatchingTheCriteriaAreSent() throws Exception {
        create(CLIENT, "{\"name\":\"Trop cher\",\"criteria\":{\"type\":\"LOCATION\",\"priceMax\":1}}")
                .andExpect(status().isCreated());
        create(CLIENT, "{\"name\":\"À vendre\",\"criteria\":{\"type\":\"VENTE\"}}")
                .andExpect(status().isCreated());
        aNewListing();

        assertThat(alerts.sendDue()).isZero();
        assertThat(notices()).isZero();
    }

    @Test
    void fCli17_theMessageDoesNotGoOutBeforeTheConfiguredHour() throws Exception {
        create(CLIENT, everything("Mes locations")).andExpect(status().isCreated());
        aNewListing();
        setting("alerts.send_hour", "24");

        assertThat(alerts.sendDue()).isZero();
        assertThat(notices()).isZero();
        setting("alerts.send_hour", "0");
        assertThat(alerts.sendDue()).isEqualTo(1);
    }

    @Test
    void fCli17_aHiddenListingIsNeverSent() throws Exception {
        create(CLIENT, everything("Mes locations")).andExpect(status().isCreated());
        aNewListing();
        jdbc.sql("UPDATE listings SET status = 'SUSPENDUE'").update();

        assertThat(alerts.sendDue()).isZero();
    }

    @Test
    void fCli17_theStopLinkWorksWithoutSigningInAndRevealsNothing() throws Exception {
        create(CLIENT, everything("À arrêter")).andExpect(status().isCreated());
        create(CLIENT, everything("À garder")).andExpect(status().isCreated());
        String token = jdbc.sql("SELECT stop_token FROM search_alerts WHERE name = 'À arrêter'")
                .query(String.class)
                .single();

        mvc.perform(post("/api/v1/public/search-alerts/" + token + "/stop")).andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM search_alerts")).isEqualTo(1);
        assertThat(jdbc.sql("SELECT name FROM search_alerts")
                        .query(String.class)
                        .single())
                .isEqualTo("À garder");
        // Le même lien rejoué, ou un lien inventé : même réponse.
        mvc.perform(post("/api/v1/public/search-alerts/" + token + "/stop")).andExpect(status().isNoContent());
        mvc.perform(post("/api/v1/public/search-alerts/inconnu/stop")).andExpect(status().isNoContent());
        assertThat(count("SELECT count(*) FROM search_alerts")).isEqualTo(1);
    }

    @Test
    void fCli17_theTokenIsLongAndDifferentForEachAlert() throws Exception {
        create(CLIENT, everything("A")).andExpect(status().isCreated());
        create(CLIENT, everything("B")).andExpect(status().isCreated());
        assertThat(count("SELECT count(DISTINCT stop_token) FROM search_alerts"))
                .isEqualTo(2);
        assertThat(count("SELECT min(length(stop_token)) FROM search_alerts")).isGreaterThanOrEqualTo(32);
        // Le jeton n'est jamais renvoyé par l'API de liste.
        mvc.perform(get("/api/v1/me/search-alerts").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$[0].stopToken").doesNotExist());
    }

    @Test
    void fCli06_theAlertsOfADeletedAccountAreErased() throws Exception {
        create(CLIENT, everything("À effacer")).andExpect(status().isCreated());
        // L'effaceur est appelé à la suppression du compte (voir AccountDeletionIT) ; ici on l'appelle directement.
        eraser(id(CLIENT));
        assertThat(count("SELECT count(*) FROM search_alerts")).isZero();
    }

    @Autowired
    org.springframework.context.ApplicationContext context;

    private void eraser(java.util.UUID user) {
        context.getBeansOfType(sn.parkimarket.user.application.AccountEraser.class)
                .values()
                .forEach(eraser -> eraser.erase(user));
    }
}
