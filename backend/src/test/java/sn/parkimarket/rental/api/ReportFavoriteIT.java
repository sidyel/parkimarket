package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;

/** F-CLI-53, F-ADM-22 signalements ; F-CLI-16 favoris. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReportFavoriteIT extends SaleSupport {

    JsonNode report(String token, String type, Object target, int expected) throws Exception {
        return send(
                "/api/v1/me/reports",
                token,
                Map.of("targetType", type, "targetId", target, "reason", "FRAUDE", "details", "Prix douteux"),
                expected);
    }

    @Test
    void fCli53_aListingCanBeReportedOnceUntilTheAdminHandlesIt() throws Exception {
        String first = report(token(CLIENT), "ANNONCE", sale, 201).get("id").asString();
        String second = report(token(CLIENT), "ANNONCE", sale, 201).get("id").asString();
        assertThat(second).isEqualTo(first);
        assertThat(count("SELECT count(*) FROM reports")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'REPORT' AND resolved_at IS NULL"))
                .isEqualTo(1);

        send("/api/v1/admin/reports/" + first + "/handle", token(CLIENT), Map.of("decision", "CLASSER"), 403);
        send("/api/v1/admin/reports/" + first + "/handle", token(ADMIN), Map.of("note", "x"), 400);
        JsonNode open = getJson("/api/v1/admin/reports", token(ADMIN));
        assertThat(open).hasSize(1);
        send(
                "/api/v1/admin/reports/" + first + "/handle",
                token(ADMIN),
                Map.of("decision", "CLASSER", "note", "Annonce corrigée"),
                200);
        send(
                "/api/v1/admin/reports/" + first + "/handle",
                token(ADMIN),
                Map.of("decision", "CLASSER", "note", "encore"),
                409);
        assertThat(getJson("/api/v1/admin/reports", token(ADMIN))).isEmpty();
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'REPORT_HANDLED'"))
                .isEqualTo(1);
        // Traité : on peut de nouveau signaler.
        report(token(CLIENT), "ANNONCE", sale, 201);
    }

    @Test
    void fCli53_aTargetThatDoesNotExistOrIsNotYoursToReportIsRefused() throws Exception {
        report(token(CLIENT), "ANNONCE", UUID.randomUUID(), 404);
        report(token(CLIENT), "PARKING", UUID.randomUUID(), 404);
        report(token(CLIENT), "AVIS", UUID.randomUUID(), 404);
        // Un message auquel on ne participe pas.
        report(token(CLIENT), "MESSAGE", UUID.randomUUID(), 404);
        // Soi-même.
        report(token(CLIENT), "UTILISATEUR", id(CLIENT), 404);
        report(token(CLIENT), "UTILISATEUR", id(OTHER_OWNER), 201);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post("/api/v1/me/reports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fCli53_aMessageOfMyConversationCanBeReported() throws Exception {
        send("/api/v1/me/conversations", token(CLIENT), Map.of("listingId", sale), 200);
        // Le message est créé directement : le contenu du message n'est pas l'objet de ce test.
        jdbc.sql("INSERT INTO messages (conversation_id, sender_id, sender_side, body)"
                        + " SELECT id, client_id, 'CLIENT', 'Bonjour' FROM conversations")
                .update();
        UUID message =
                jdbc.sql("SELECT id FROM messages LIMIT 1").query(UUID.class).single();
        report(token(CLIENT), "MESSAGE", message, 201);
        report(token(OTHER_OWNER), "MESSAGE", message, 404);
    }

    @Test
    void fCli53_reportsPerPersonAndPerDayAreLimited() throws Exception {
        jdbc.sql("UPDATE settings SET value = '2' WHERE key = 'reports.rate_limit_per_day'")
                .update();
        report(token(CLIENT), "UTILISATEUR", id(OTHER_OWNER), 201);
        report(token(CLIENT), "UTILISATEUR", id(OWNER), 201);
        report(token(CLIENT), "UTILISATEUR", id(ADMIN), 429);
        jdbc.sql("UPDATE settings SET value = '20' WHERE key = 'reports.rate_limit_per_day'")
                .update();
    }

    @Test
    void fCli16_aFavoriteIsAddedOnceRemovedAndListed() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(put("/api/v1/me/favorites/" + sale).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                    .andExpect(status().isNoContent());
        }
        assertThat(count("SELECT count(*) FROM favorites")).isEqualTo(1);
        JsonNode mine = getJson("/api/v1/me/favorites", token(CLIENT));
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("path").asString()).startsWith("/vehicule/");
        // Les favoris d'un autre ne sont pas les miens.
        assertThat(getJson("/api/v1/me/favorites", token(OTHER_OWNER))).isEmpty();

        mvc.perform(delete("/api/v1/me/favorites/" + sale).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/me/favorites/" + sale).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isNoContent());
        assertThat(getJson("/api/v1/me/favorites", token(CLIENT))).isEmpty();
    }

    @Test
    void fCli16_anUnknownOrOfflineListingCannotBeAFavorite() throws Exception {
        mvc.perform(put("/api/v1/me/favorites/" + UUID.randomUUID()).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isNotFound());
        jdbc.sql("UPDATE listings SET status = 'SUSPENDUE' WHERE id = :id")
                .param("id", sale)
                .update();
        mvc.perform(put("/api/v1/me/favorites/" + sale).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isNotFound());
    }

    @Test
    void sec_noFavoritesWithoutAnAccount() throws Exception {
        mvc.perform(put("/api/v1/me/favorites/" + sale)).andExpect(status().isUnauthorized());
    }

    @Test
    void fAdm22_aWarningReachesThePersonConcernedWithTheAdminsText() throws Exception {
        String id = report(token(CLIENT), "ANNONCE", sale, 201).get("id").asString();
        JsonNode open = getJson("/api/v1/admin/reports", token(ADMIN));
        assertThat(open.get(0).get("subjectUserId").asString())
                .isEqualTo(id(OWNER).toString());

        send("/api/v1/admin/reports/" + id + "/handle", token(ADMIN), Map.of("decision", "AVERTIR"), 400);
        long before = count("SELECT count(*) FROM notifications WHERE type = 'REPORT_WARNING'");
        send(
                "/api/v1/admin/reports/" + id + "/handle",
                token(ADMIN),
                Map.of("decision", "AVERTIR", "warning", "Corrigez le prix affiché.", "note", "Premier avertissement"),
                200);

        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'REPORT_WARNING'"))
                .isEqualTo(before + 1);
        assertThat(jdbc.sql("SELECT body FROM notifications WHERE type = 'REPORT_WARNING'")
                        .query(String.class)
                        .single())
                .contains("Corrigez le prix affiché.");
        assertThat(jdbc.sql("SELECT user_id FROM notifications WHERE type = 'REPORT_WARNING'")
                        .query(java.util.UUID.class)
                        .single())
                .isEqualTo(id(OWNER));
        assertThat(jdbc.sql("SELECT decision FROM reports").query(String.class).single())
                .isEqualTo("AVERTIR");
    }

    @Test
    void fAdm22_aSuspensionDecisionIsRecordedAndPointsToThePersonToSuspend() throws Exception {
        String id = report(token(CLIENT), "UTILISATEUR", id(OTHER_OWNER), 201)
                .get("id")
                .asString();
        assertThat(getJson("/api/v1/admin/reports", token(ADMIN))
                        .get(0)
                        .get("subjectUserId")
                        .asString())
                .isEqualTo(id(OTHER_OWNER).toString());
        long audits = count("SELECT count(*) FROM audit_logs WHERE action = 'REPORT_HANDLED'");
        send(
                "/api/v1/admin/reports/" + id + "/handle",
                token(ADMIN),
                Map.of("decision", "SUSPENDRE", "note", "Fraude avérée"),
                200);
        assertThat(jdbc.sql("SELECT decision FROM reports").query(String.class).single())
                .isEqualTo("SUSPENDRE");
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'REPORT_HANDLED'"))
                .isEqualTo(audits + 1);
    }
}
