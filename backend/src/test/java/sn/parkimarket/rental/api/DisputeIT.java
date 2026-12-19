package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.image.TestImages;

/**
 * F-CLI-54, F-ADM-40, F-ADM-41 : litige sur une location. Ouverture pendant la location ou dans le délai après le
 * retour, reversements bloqués, décision de l'administrateur (motif obligatoire), dette si l'établissement a déjà été
 * payé.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DisputeIT extends MoneyIT {

    /** Les décisions écrivent au journal d'audit ; d'autres classes comptent ces lignes. */
    @AfterEach
    void cleanAudit() {
        jdbc.sql("DELETE FROM audit_logs WHERE action = 'ADMIN_ALERT_HANDLED'").update();
    }

    private String running() throws Exception {
        verifyIdentity();
        String reservation = paid(0);
        checkIn(token(OWNER), reservation).andExpect(status().isOk());
        return reservation;
    }

    /** Louée, rendue (fonds libérés : un reversement à régler) puis contestée. */
    private String returned() throws Exception {
        String reservation = running();
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/return")
                .andExpect(status().isOk());
        return reservation;
    }

    private ResultActions open(String who, String reservation, String reason, String description) throws Exception {
        String base = who.equals(CLIENT) ? "/api/v1/me/reservations/" : "/api/v1/owner/reservations/";
        return mvc.perform(multipart(base + reservation + "/disputes")
                .file(new MockMultipartFile("photos", "p.png", "image/png", TestImages.png(800, 600)))
                .param("reason", reason)
                .param("description", description)
                .header(HttpHeaders.AUTHORIZATION, token(who)));
    }

    private ResultActions handle(String reservation, String decision, Long amount, String note) throws Exception {
        UUID alert = jdbc.sql("SELECT id FROM admin_alerts WHERE type = 'RENTAL_DISPUTE' AND entity_id ="
                        + " CAST(:id AS uuid) AND resolved_at IS NULL")
                .param("id", reservation)
                .query(UUID.class)
                .single();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("note", note);
        body.put("decision", decision);
        body.put("amount", amount);
        return mvc.perform(post("/api/v1/admin/alerts/" + alert + "/handle")
                .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private String payoutStates() {
        return jdbc.sql(
                        "SELECT coalesce(string_agg(status || ' ' || amount, ',' ORDER BY created_at), '') FROM payouts")
                .query(String.class)
                .single();
    }

    private long refunded(String reservation) {
        return jdbc.sql("SELECT coalesce(sum(r.amount), 0) FROM refunds r JOIN payments p ON p.id = r.payment_id"
                        + " WHERE p.transaction_id = CAST(:id AS uuid) AND r.status <> 'ECHOUE'")
                .param("id", reservation)
                .query(Long.class)
                .single();
    }

    private long paidAmount(String reservation) {
        return jdbc.sql("SELECT coalesce(sum(amount), 0) FROM payments WHERE status = 'SUCCES' AND transaction_id ="
                        + " CAST(:id AS uuid)")
                .param("id", reservation)
                .query(Long.class)
                .single();
    }

    // ----- ouverture -----

    @Test
    void fCli54_aClientOpensADisputeWithReasonDescriptionAndPhotosAndTheFundsAreBlocked() throws Exception {
        String reservation = returned();
        assertThat(payoutStates()).startsWith("A_REVERSER");

        open(CLIENT, reservation, "Véhicule rendu abîmé", "Rayure sur la portière à la remise")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.openedBy").value("CLIENT"))
                .andExpect(jsonPath("$.status").value("OUVERT"))
                .andExpect(jsonPath("$.clientFiles.length()").value(1));

        assertThat(statusOf(reservation)).isEqualTo("EN_LITIGE");
        assertThat(payoutStates()).startsWith("BLOQUE");
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'RENTAL_DISPUTE' AND resolved_at IS NULL"))
                .isEqualTo(1);
        // Un seul litige ouvert à la fois.
        open(CLIENT, reservation, "Autre", "Autre").andExpect(status().isConflict());
    }

    @Test
    void fCli54_reasonAndDescriptionAreMandatory() throws Exception {
        String reservation = returned();
        open(CLIENT, reservation, " ", "Rayure").andExpect(status().isBadRequest());
        open(CLIENT, reservation, "Rayure", " ").andExpect(status().isBadRequest());
        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
    }

    @Test
    void fCli54_theWindowAfterTheReturnIsASettingAndClosesTheDispute() throws Exception {
        String reservation = returned();
        jdbc.sql("UPDATE reservations SET returned_at = now() - interval '73 hours' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        open(CLIENT, reservation, "Rayure", "Constatée après coup")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DISPUTE_WINDOW_CLOSED"));
        jdbc.sql("UPDATE settings SET value = '96' WHERE key = 'dispute.rental_window_hours'")
                .update();
        try {
            open(CLIENT, reservation, "Rayure", "Constatée après coup").andExpect(status().isOk());
        } finally {
            jdbc.sql("UPDATE settings SET value = '72' WHERE key = 'dispute.rental_window_hours'")
                    .update();
        }
    }

    @Test
    void fCli54_aDisputeOnARunningRentalKeepsTheHeldFundsHeld() throws Exception {
        String reservation = running();
        open(OWNER, reservation, "Client injoignable", "Le véhicule n'est pas rendu")
                .andExpect(status().isOk());
        assertThat(statusOf(reservation)).isEqualTo("EN_LITIGE");
        // « Véhicule rendu » est refusé tant que le litige n'est pas tranché.
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/return")
                .andExpect(status().is4xxClientError());
        assertThat(payoutStates()).isEmpty();
    }

    @Test
    void sec_otherPeopleNeitherOpenNorReadADispute() throws Exception {
        String reservation = returned();
        open(OTHER_OWNER, reservation, "Rayure", "Pas à lui").andExpect(status().isNotFound());
        open(CLIENT, reservation, "Rayure", "Rayure").andExpect(status().isOk());
        mvc.perform(get("/api/v1/owner/reservations/" + reservation + "/disputes")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/reservations/" + reservation + "/dispute-file")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isForbidden());
    }

    @Test
    void fCli54_theOtherSideAnswersOnceAndTheAdminFileShowsBothVersions() throws Exception {
        String reservation = returned();
        open(CLIENT, reservation, "Rayure", "La rayure existait à la remise").andExpect(status().isOk());
        mvc.perform(multipart("/api/v1/owner/reservations/" + reservation + "/disputes/response")
                        .param("description", "La rayure n'était pas là au départ, voir les photos")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.response").value("La rayure n'était pas là au départ, voir les photos"));
        // Le client qui a ouvert ne répond pas à lui-même, et on ne répond qu'une fois.
        mvc.perform(multipart("/api/v1/me/reservations/" + reservation + "/disputes/response")
                        .param("description", "Encore")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isConflict());

        mvc.perform(get("/api/v1/admin/reservations/" + reservation + "/dispute-file")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disputes[0].description").value("La rayure existait à la remise"))
                .andExpect(jsonPath("$.disputes[0].response").exists())
                .andExpect(jsonPath("$.inspections.length()").value(1))
                .andExpect(jsonPath("$.inspections[0].type").value("DEPART"));
        // F-ADM-41 : la conversation (vide tant qu'il n'y a pas de message).
        mvc.perform(get("/api/v1/admin/reservations/" + reservation + "/conversation")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(status().isOk());
    }

    // ----- décision -----

    @Test
    void fAdm40_theDecisionNeedsAReasonAndAChoice() throws Exception {
        String reservation = returned();
        open(CLIENT, reservation, "Rayure", "Rayure").andExpect(status().isOk());
        handle(reservation, "REJET", null, " ").andExpect(status().isBadRequest());
        handle(reservation, null, null, "Photos vues").andExpect(status().isBadRequest());
        handle(reservation, "REMBOURSEMENT_PARTIEL", null, "Photos vues").andExpect(status().isBadRequest());
        assertThat(statusOf(reservation)).isEqualTo("EN_LITIGE");
    }

    @Test
    void fAdm40_rejectingTheDisputeUnblocksThePayoutAndEndsTheRental() throws Exception {
        String reservation = returned();
        String before = payoutStates();
        open(CLIENT, reservation, "Rayure", "Rayure").andExpect(status().isOk());
        handle(reservation, "REJET", null, "Les photos de départ montrent déjà la rayure")
                .andExpect(status().isOk());
        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
        assertThat(payoutStates()).isEqualTo(before);
        assertThat(count("SELECT count(*) FROM commissions WHERE kind = 'DETTE'"))
                .isZero();
    }

    @Test
    void fAdm40_aPartialRefundIsTakenFromTheBlockedPayout() throws Exception {
        String reservation = returned();
        long paid = paidAmount(reservation);
        open(CLIENT, reservation, "Rayure", "Rayure").andExpect(status().isOk());
        handle(reservation, "REMBOURSEMENT_PARTIEL", 10_000L, "Réparation de la portière")
                .andExpect(status().isOk());
        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
        assertThat(refunded(reservation)).isEqualTo(10_000);
        assertThat(count("SELECT count(*) FROM payouts WHERE status = 'BLOQUE'"))
                .isZero();
        // L'établissement ne touche que sa part de ce qui reste, sans dette.
        long payout = count("SELECT coalesce(sum(amount), 0) FROM payouts WHERE status = 'A_REVERSER'");
        assertThat(payout).isLessThan(paid - 10_000);
        assertThat(count("SELECT count(*) FROM commissions WHERE kind = 'DETTE'"))
                .isZero();
    }

    @Test
    void fAdm40_aFullRefundCancelsThePayout() throws Exception {
        String reservation = returned();
        open(CLIENT, reservation, "Véhicule non conforme", "Ce n'était pas le véhicule réservé")
                .andExpect(status().isOk());
        handle(reservation, "REMBOURSEMENT_TOTAL", null, "Non-conformité constatée")
                .andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM payouts WHERE status = 'A_REVERSER'"))
                .isZero();
        assertThat(count("SELECT count(*) FROM commissions WHERE kind = 'DETTE'"))
                .isZero();
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/disputes")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$[0].decision").value("REMBOURSEMENT_TOTAL"))
                .andExpect(jsonPath("$[0].decisionNote").value("Non-conformité constatée"));
    }

    @Test
    void fAdm40_whenThePayoutIsAlreadySettledTheDecidedAmountBecomesADebtDeductedNextTime() throws Exception {
        String reservation = returned();
        // L'administrateur a déjà réglé le reversement avant l'ouverture du litige.
        jdbc.sql("UPDATE payouts SET status = 'REVERSE'").update();
        open(CLIENT, reservation, "Rayure", "Rayure").andExpect(status().isOk());
        // Rien à bloquer : le reversement est déjà parti.
        assertThat(count("SELECT count(*) FROM payouts WHERE status = 'BLOQUE'"))
                .isZero();
        handle(reservation, "REMBOURSEMENT_PARTIEL", 10_000L, "Réparation de la portière")
                .andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM commissions WHERE kind = 'DETTE' AND status = 'A_REGLER'"))
                .isEqualTo(1);
        assertThat(count("SELECT amount FROM commissions WHERE kind = 'DETTE'")).isPositive();
        assertThat(jdbc.sql("SELECT direction FROM commissions WHERE kind = 'DETTE'")
                        .query(String.class)
                        .single())
                .isEqualTo("DUE_PAR_PROPRIETAIRE");
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/disputes")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$[0].debtAmount").isNumber());
    }

    @Test
    void fAdm40_aDepositWithholdingIsRecordedWithoutMovingAnyPlatformMoney() throws Exception {
        String reservation = returned();
        jdbc.sql("UPDATE reservations SET deposit_amount = 80000 WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        open(OWNER, reservation, "Dégâts", "Pare-chocs fendu").andExpect(status().isOk());
        handle(reservation, "RETENUE_CAUTION", 30_000L, "Dégâts constatés sur photos")
                .andExpect(status().isOk());
        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
        assertThat(refunded(reservation)).isZero();
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'RENTAL_DISPUTE' AND resolved_at IS NULL"))
                .isZero();
    }
}
