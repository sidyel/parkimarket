package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;

/** F-CLI-51, F-ADM-21, F-PRO-60, RG-40, RG-41 : les avis. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReviewIT extends MoneyIT {

    String finishedRental(int dayOffset) throws Exception {
        String id = reserve("ESPECES", dayOffset);
        jdbc.sql("UPDATE reservations SET status = 'TERMINEE', returned_at = now() WHERE id = CAST(:id AS uuid)")
                .param("id", id)
                .update();
        return id;
    }

    JsonNode review(String token, String type, String transaction, int rating, int expected) throws Exception {
        var response = mvc.perform(post("/api/v1/me/reviews")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "transactionType", type,
                                "transactionId", transaction,
                                "rating", rating,
                                "comment", "Très bien"))))
                .andExpect(status().is(expected))
                .andReturn()
                .getResponse();
        return json.readTree(response.getContentAsString());
    }

    JsonNode publicReviews() throws Exception {
        return json.readTree(mvc.perform(get("/api/v1/public/parkings/parc-argent/reviews"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    }

    ResultActionsHelper admin() {
        return new ResultActionsHelper();
    }

    class ResultActionsHelper {
        JsonNode hide(String id, String reason, int expected) throws Exception {
            var response = mvc.perform(post("/api/v1/admin/reviews/" + id + "/hide")
                            .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(json.writeValueAsString(Map.of("reason", reason))))
                    .andExpect(status().is(expected))
                    .andReturn()
                    .getResponse();
            return json.readTree(response.getContentAsString());
        }
    }

    @Test
    void rg40_aReviewNeedsAFinishedTransactionAndOnlyOnePerTransaction() throws Exception {
        String rental = reserve("ESPECES", 1);
        assertThat(review(token(CLIENT), "LOCATION", rental, 5, 409).get("code").asString())
                .isEqualTo("REVIEW_NOT_ELIGIBLE");

        jdbc.sql("UPDATE reservations SET status = 'TERMINEE', returned_at = now() WHERE id = CAST(:id AS uuid)")
                .param("id", rental)
                .update();
        review(token(CLIENT), "LOCATION", rental, 5, 201);
        assertThat(review(token(CLIENT), "LOCATION", rental, 4, 409).get("code").asString())
                .isEqualTo("REVIEW_ALREADY_EXISTS");
        // Le client d'un autre : pas de lien avec cette transaction.
        review(token(OTHER_OWNER), "LOCATION", rental, 4, 409);
        review(token(CLIENT), "LOCATION", finishedRental(10), 0, 400);
        review(token(CLIENT), "LOCATION", finishedRental(12), 6, 400);
    }

    @Test
    void rg40_theReviewMustBeGivenWithinThirtyDays() throws Exception {
        String rental = finishedRental(1);
        jdbc.sql("UPDATE reservations SET returned_at = now() - interval '31 days' WHERE id = CAST(:id AS uuid)")
                .param("id", rental)
                .update();
        assertThat(review(token(CLIENT), "LOCATION", rental, 5, 409).get("code").asString())
                .isEqualTo("REVIEW_TOO_LATE");
    }

    @Test
    void rg40_theReviewCanBeEditedForFortyEightHours() throws Exception {
        String id = review(token(CLIENT), "LOCATION", finishedRental(1), 3, 201)
                .get("id")
                .asString();
        mvc.perform(put("/api/v1/me/reviews/" + id)
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":4,\"comment\":\"Mieux que prévu\"}"))
                .andExpect(status().isOk());
        jdbc.sql("UPDATE reviews SET created_at = now() - interval '49 hours'").update();
        mvc.perform(put("/api/v1/me/reviews/" + id)
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":1}"))
                .andExpect(status().isConflict());
    }

    @Test
    void rg41_theAverageIgnoresHiddenReviewsAndAHiddenReviewNeedsAReason() throws Exception {
        String five = review(token(CLIENT), "LOCATION", finishedRental(1), 5, 201)
                .get("id")
                .asString();
        String three = review(token(CLIENT), "LOCATION", finishedRental(10), 3, 201)
                .get("id")
                .asString();
        JsonNode both = publicReviews();
        assertThat(both.get("count").asLong()).isEqualTo(2);
        assertThat(both.get("average").asDouble()).isEqualTo(4.0);
        // Seul le prénom de l'auteur est public.
        assertThat(both.get("items").get(0).get("author").asString()).doesNotContain(" ");

        admin().hide(three, " ", 400);
        mvc.perform(post("/api/v1/admin/reviews/" + three + "/hide")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"x\"}"))
                .andExpect(status().isForbidden());
        admin().hide(three, "Propos injurieux", 200);

        JsonNode visible = publicReviews();
        assertThat(visible.get("count").asLong()).isEqualTo(1);
        assertThat(visible.get("average").asDouble()).isEqualTo(5.0);
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'REVIEW_HIDDEN'"))
                .isEqualTo(1);
        assertThat(five).isNotBlank();
    }

    @Test
    void fPro_theEstablishmentRepliesAndOnlyItsOwnReviews() throws Exception {
        String id = review(token(CLIENT), "LOCATION", finishedRental(1), 4, 201)
                .get("id")
                .asString();
        mvc.perform(post("/api/v1/owner/parkings/" + parking + "/reviews/" + id + "/reply")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Merci\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/owner/parkings/" + parking + "/reviews/" + id + "/reply")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Merci beaucoup\"}"))
                .andExpect(status().isOk());
        assertThat(publicReviews().get("items").get(0).get("ownerReply").asString())
                .isEqualTo("Merci beaucoup");
    }

    @Test
    void sec_noReviewWithoutAnAccount() throws Exception {
        mvc.perform(post("/api/v1/me/reviews")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fPro60_theDashboardShowsTheRecentReviewsAndTheAverageWithoutHiddenOnes() throws Exception {
        String first = review(token(CLIENT), "LOCATION", finishedRental(1), 5, 201)
                .get("id")
                .asString();
        review(token(CLIENT), "LOCATION", finishedRental(3), 3, 201);

        var dashboard = json.readTree(mvc.perform(get("/api/v1/owner/parkings/" + parking + "/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(dashboard.get("reviewCount").asInt()).isEqualTo(2);
        assertThat(dashboard.get("reviewAverage").asDouble()).isEqualTo(4.0);
        assertThat(dashboard.get("recentReviews")).hasSize(2);

        admin().hide(first, "Propos injurieux", 200);
        var after = json.readTree(mvc.perform(get("/api/v1/owner/parkings/" + parking + "/dashboard")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
        assertThat(after.get("reviewCount").asInt()).isEqualTo(1);
        assertThat(after.get("reviewAverage").asDouble()).isEqualTo(3.0);
    }
}
