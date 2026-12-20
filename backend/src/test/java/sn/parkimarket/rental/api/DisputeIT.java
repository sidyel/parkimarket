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
import sn.parkimarket.finance.domain.CommissionCalculator;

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
        jdbc.sql("DELETE FROM audit_logs WHERE action IN ('ADMIN_ALERT_HANDLED', 'ADMIN_CONVERSATION_READ')")
                .update();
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
        giveBack(token(OWNER), reservation).andExpect(status().isOk());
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
        assertThat(payoutStates()).isEmpty();
    }

    @Test
    void fCli54_theReturnIsRecordedDuringADisputeAndTheFundsStayBlockedUntilTheDecision() throws Exception {
        String reservation = running();
        open(OWNER, reservation, "Client injoignable", "Le véhicule n'est pas rendu")
                .andExpect(status().isOk());
        // « Véhicule rendu » reste possible : le constat de retour est enregistré, la location reste en litige.
        giveBack(token(OWNER), reservation).andExpect(status().isOk());
        assertThat(statusOf(reservation)).isEqualTo("EN_LITIGE");
        assertThat(jdbc.sql("SELECT count(*) FROM inspections WHERE type = 'RETOUR' AND reservation_id ="
                                + " CAST(:id AS uuid)")
                        .param("id", reservation)
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT returned_at IS NOT NULL FROM reservations WHERE id = CAST(:id AS uuid)")
                        .param("id", reservation)
                        .query(Boolean.class)
                        .single())
                .isTrue();
        assertThat(payoutStates()).isEmpty();
        // Un seul retour.
        giveBack(token(OWNER), reservation).andExpect(status().isConflict());

        handle(reservation, "REJET", null, "Le constat de retour est conforme").andExpect(status().isOk());
        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
        assertThat(payoutStates()).startsWith("A_REVERSER");
    }

    @Test
    void fAdm41_theAdminReadsTheConversationWithoutMaskingAndEveryReadIsLogged() throws Exception {
        String reservation = running();
        String conversation = json.readTree(mvc.perform(post("/api/v1/me/conversations")
                                .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"listingId\":\"" + listing + "\"}"))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
        String text = "Appelez-moi au +221 77 123 45 67 ou client@example.com";
        mvc.perform(multipart("/api/v1/me/conversations/" + conversation + "/messages")
                        .param("body", text)
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk());
        open(CLIENT, reservation, "Dégâts", "Rayure").andExpect(status().isOk());
        // Sans engagement, les parties verraient les coordonnées masquées : on simule ce cas.
        jdbc.sql("UPDATE reservations SET status = 'ANNULEE_CLIENT'").update();
        String seenByClient = mvc.perform(get("/api/v1/me/conversations/" + conversation)
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(seenByClient).doesNotContain("77 123 45 67").doesNotContain("client@example.com");

        for (int reads = 1; reads <= 2; reads++) {
            mvc.perform(get("/api/v1/admin/reservations/" + reservation + "/conversation")
                            .header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.messages[0].body").value(text));
            assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'ADMIN_CONVERSATION_READ'"))
                    .isEqualTo(reads);
        }
        // Un autre rôle ne lit pas, et rien n'est journalisé.
        mvc.perform(get("/api/v1/admin/reservations/" + reservation + "/conversation")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isForbidden());
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'ADMIN_CONVERSATION_READ'"))
                .isEqualTo(2);
    }

    @Test
    void rg21_afterARefundTheCommissionAlreadyRetainedFollowsWhatTheParkingKeepsAndTheDifferenceIsItsCredit()
            throws Exception {
        String reservation = returned();
        long paid = paidAmount(reservation);
        int rate = jdbc.sql("SELECT commission_rate_bp FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(Integer.class)
                .single();
        long before = CommissionCalculator.commission(paid, rate, null);
        long after = CommissionCalculator.commission(paid - 10_000, rate, null);
        assertThat(retained()).isEqualTo(before);
        // Le reversement est déjà réglé : la différence de commission est un crédit, déduit de la dette du litige.
        jdbc.sql("UPDATE payouts SET status = 'REVERSE'").update();
        open(CLIENT, reservation, "Rayure", "Rayure").andExpect(status().isOk());
        handle(reservation, "REMBOURSEMENT_PARTIEL", 10_000L, "Réparation de la portière")
                .andExpect(status().isOk());

        assertThat(retained()).isEqualTo(after);
        assertThat(before - after).isPositive();
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/disputes")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$[0].commissionCredit").value(before - after))
                .andExpect(jsonPath("$[0].debtAmount").value(10_000 - (before - after)));
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE kind = 'DETTE'"))
                .isEqualTo(10_000 - (before - after));
    }

    @Test
    void rg21_withTheFundsStillBlockedTheCommissionIsRecalculatedAndNoDebtIsCreated() throws Exception {
        String reservation = returned();
        long paid = paidAmount(reservation);
        int rate = jdbc.sql("SELECT commission_rate_bp FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(Integer.class)
                .single();
        long kept = paid - 10_000;
        long commission = CommissionCalculator.commission(kept, rate, null);
        open(CLIENT, reservation, "Rayure", "Rayure").andExpect(status().isOk());
        handle(reservation, "REMBOURSEMENT_PARTIEL", 10_000L, "Réparation de la portière")
                .andExpect(status().isOk());
        assertThat(retained()).isEqualTo(commission);
        // L'établissement reçoit exactement ce qu'il garde moins la commission recalculée.
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM payouts WHERE status = 'A_REVERSER'"))
                .isEqualTo(kept - commission);
        assertThat(count("SELECT count(*) FROM commissions WHERE kind = 'DETTE'"))
                .isZero();
    }

    @Test
    void rg21_aFullRefundCancelsTheRetainedCommissionToo() throws Exception {
        String reservation = returned();
        open(CLIENT, reservation, "Non conforme", "Autre véhicule").andExpect(status().isOk());
        handle(reservation, "REMBOURSEMENT_TOTAL", null, "Non-conformité constatée")
                .andExpect(status().isOk());
        assertThat(retained()).isZero();
    }

    private long retained() {
        return count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'RETENUE'");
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
                .andExpect(jsonPath("$.inspections.length()").value(2))
                .andExpect(jsonPath("$.inspections[0].type").value("DEPART"))
                .andExpect(jsonPath("$.inspections[1].type").value("RETOUR"));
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
    void s13_2_bothPartiesAreToldWhenADisputeIsOpenedAndWhenItIsDecided() throws Exception {
        String reservation = returned();
        open(CLIENT, reservation, "Rayure", "Rayure").andExpect(status().isOk());
        // Le client a ouvert : l'établissement est prévenu (une seule fois par personne), pas le client lui-même.
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RENTAL_DISPUTE_OPENED'"))
                .isPositive();
        long toClient = count("SELECT count(*) FROM notifications WHERE type = 'RENTAL_DISPUTE_DECIDED'");
        assertThat(toClient).isZero();

        handle(reservation, "REJET", null, "Les photos de départ montrent déjà la rayure")
                .andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RENTAL_DISPUTE_DECIDED'"))
                .isGreaterThanOrEqualTo(2);
        assertThat(count("SELECT count(DISTINCT user_id) FROM notifications WHERE type = 'RENTAL_DISPUTE_DECIDED'"))
                .isGreaterThanOrEqualTo(2);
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
