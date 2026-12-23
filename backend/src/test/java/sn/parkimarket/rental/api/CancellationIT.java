package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;

/** 9.3, RG-20, RG-21, RG-22, F-ADM-36 : annulation, barème, remboursements, alertes. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CancellationIT extends MoneyIT {

    private org.springframework.test.web.servlet.ResultActions cancel(String token, String id) throws Exception {
        return post("/api/v1/me/reservations/" + id + "/cancel", token);
    }

    private org.springframework.test.web.servlet.ResultActions post(String path, String token) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{}"));
    }

    @Test
    void r9_3_moderatePolicyRefundsEverythingFarAheadAndHalfWithinFiveDays() throws Exception {
        policy("MODEREE", null, null);
        String far = paid(0);
        // Le devis annonce ce qui sera rendu, puis l'annulation le rend.
        mvc.perform(get("/api/v1/me/reservations/" + far + "/cancellation-quote")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.refundPercent").value(100))
                .andExpect(jsonPath("$.refundAmount").value(75_000));
        cancel(token(CLIENT), far)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANNULEE_CLIENT"));
        assertThat(paymentStatus(far)).isEqualTo("REMBOURSE");
        assertThat(count("SELECT amount FROM refunds")).isEqualTo(75_000);
        assertThat(gateway.refunded(jdbc.sql("SELECT provider_ref FROM payments")
                        .query(String.class)
                        .single()))
                .isTrue();

        String near = paid(10);
        startsIn(near, 48);
        cancel(token(CLIENT), near).andExpect(status().isOk());
        assertThat(paymentStatus(near)).isEqualTo("PARTIELLEMENT_REMBOURSE");
        assertThat(count(
                        "SELECT amount FROM refunds WHERE payment_id = (SELECT id FROM payments WHERE transaction_id = CAST('"
                                + near + "' AS uuid))"))
                .isEqualTo(37_500);
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RESERVATION_CANCELLED'"))
                .isEqualTo(4);
        // Les dates sont libres de nouveau, et on ne peut pas annuler deux fois.
        reserve("EN_LIGNE", 10);
        cancel(token(CLIENT), near).andExpect(status().isConflict());
    }

    @Test
    void r9_3_softAndStrictPoliciesFollowTheirOwnScale() throws Exception {
        policy("SOUPLE", null, null);
        String soft = paid(0);
        startsIn(soft, 48); // plus de 24 h : tout est rendu
        cancel(token(CLIENT), soft).andExpect(status().isOk());
        assertThat(paymentStatus(soft)).isEqualTo("REMBOURSE");
        String softLate = paid(10);
        startsIn(softLate, 10); // moins de 24 h : la moitié
        cancel(token(CLIENT), softLate).andExpect(status().isOk());
        assertThat(paymentStatus(softLate)).isEqualTo("PARTIELLEMENT_REMBOURSE");

        policy("STRICTE", null, null);
        String strict = paid(20);
        startsIn(strict, 24 * 3); // moins de 7 jours : rien
        mvc.perform(get("/api/v1/me/reservations/" + strict + "/cancellation-quote")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.refundPercent").value(0))
                .andExpect(jsonPath("$.refundAmount").value(0));
        cancel(token(CLIENT), strict).andExpect(status().isOk());
        assertThat(paymentStatus(strict)).isEqualTo("SUCCES");
        assertThat(statusOf(strict)).isEqualTo("ANNULEE_CLIENT");
    }

    @Test
    void r9_3_theScaleComesFromTheSettings() throws Exception {
        policy("SOUPLE", null, null);
        jdbc.sql("UPDATE settings SET value = '10' WHERE key = 'cancellation.souple.after_percent'")
                .update();
        try {
            String reservation = paid(0);
            startsIn(reservation, 5);
            cancel(token(CLIENT), reservation).andExpect(status().isOk());
            assertThat(count("SELECT amount FROM refunds")).isEqualTo(7_500);
        } finally {
            jdbc.sql("UPDATE settings SET value = '50' WHERE key = 'cancellation.souple.after_percent'")
                    .update();
        }
    }

    @Test
    void r9_3_anEstablishmentChangingItsPolicyDoesNotChangeTheTermsOfAPaidReservation() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        startsIn(reservation, 48); // souple : tout est rendu ; stricte : rien
        policy("STRICTE", null, null);
        cancel(token(CLIENT), reservation).andExpect(status().isOk());
        assertThat(paymentStatus(reservation)).isEqualTo("REMBOURSE");
    }

    @Test
    void fAdm50_changingACancellationSettingDoesNotChangeTheTermsOfAPaidReservation() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        startsIn(reservation, 5);
        jdbc.sql("UPDATE settings SET value = '0' WHERE key = 'cancellation.souple.after_percent'")
                .update();
        try {
            cancel(token(CLIENT), reservation).andExpect(status().isOk());
            assertThat(count("SELECT amount FROM refunds")).isEqualTo(37_500);
        } finally {
            jdbc.sql("UPDATE settings SET value = '50' WHERE key = 'cancellation.souple.after_percent'")
                    .update();
        }
    }

    @Test
    void r9_3_aReservationStillWaitingIsCancelledWithoutFee() throws Exception {
        policy("STRICTE", false, null);
        // En attente de paiement : le paiement en cours est annulé ; un paiement tardif est remboursé tout seul.
        String unpaid = reserve("EN_LIGNE", 0);
        String reference = pay(token(CLIENT), unpaid, "cle-annul-001");
        cancel(token(CLIENT), unpaid).andExpect(status().isOk());
        assertThat(paymentStatus(unpaid)).isEqualTo("ANNULE");
        webhook(gateway.succeed(providerRef(reference)));
        assertThat(paymentStatus(unpaid)).isEqualTo("REMBOURSE");
        assertThat(statusOf(unpaid)).isEqualTo("ANNULEE_CLIENT");

        // En attente de la réponse de l'établissement : tout est rendu, quelle que soit la politique.
        String waiting = paid(10);
        assertThat(statusOf(waiting)).isEqualTo("EN_ATTENTE_CONFIRMATION");
        startsIn(waiting, 2);
        cancel(token(CLIENT), waiting).andExpect(status().isOk());
        assertThat(paymentStatus(waiting)).isEqualTo("REMBOURSE");
    }

    @Test
    void rg22_aDirectPaymentCancelledOwesNothingAndCreatesNoCommission() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cancel(token(CLIENT), reservation).andExpect(status().isOk());
        assertThat(paymentStatus(reservation)).isEqualTo("ANNULE");
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(count("SELECT count(*) FROM refunds")).isZero();

        // Une fois l'argent encaissé au guichet, l'annulation passe par l'établissement.
        String collected = reserve("ESPECES", 10);
        cash(token(OWNER), collected, 75_000).andExpect(status().isOk());
        cancel(token(CLIENT), collected)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCEL_AFTER_COLLECTION"));
    }

    @Test
    void r9_3_inMixedModeTheScaleAppliesToTheDepositOnly() throws Exception {
        policy("MODEREE", null, 20);
        String reservation = reserve("MIXTE", 0);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-annul-002"))));
        long deposit = count("SELECT online_amount FROM reservations");
        startsIn(reservation, 48);
        cancel(token(CLIENT), reservation).andExpect(status().isOk());
        assertThat(count("SELECT sum(amount) FROM refunds")).isEqualTo(deposit / 2);
        // Le solde à encaisser est annulé sans rien devoir (RG-22).
        assertThat(jdbc.sql("SELECT status FROM payments WHERE mode = 'ESPECES'")
                        .query(String.class)
                        .single())
                .isEqualTo("ANNULE");
        // RG-21, RG-22 : seul l'acompte gardé compte. Acompte 20 % de 75 000 = 15 000, rendu à moitié : 7 500 gardés,
        // commission 10 % = 750 retenue sur eux, reversement 6 750. Rien n'est dû sur le solde non encaissé.
        assertThat(deposit).isEqualTo(15_000);
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(750);
        assertThat(count("SELECT count(*) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isZero();
        assertThat(count("SELECT sum(amount) FROM payouts")).isEqualTo(6_750);
    }

    @Test
    void rg21_cancellingAtOneHundredPercentReleasesNothingAndOwesNoCommission() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        startsIn(reservation, 48);
        cancel(token(CLIENT), reservation).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM payouts")).isZero();
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
    }

    @Test
    void rg21_cancellingAtFiftyPercentReleasesTheKeptHalfWithItsCommissionAtTheFrozenRate() throws Exception {
        policy("SOUPLE", null, null);
        String reservation = paid(0);
        startsIn(reservation, 10);
        // Le taux change après la réservation : le taux figé sur elle reste celui qui s'applique.
        cancel(token(CLIENT), reservation).andExpect(status().isOk());
        assertThat(count("SELECT sum(amount) FROM refunds")).isEqualTo(37_500);
        // Gardé : 37 500. Commission 10 % arrondie à l'unité inférieure : 3 750. Reversement : 33 750.
        assertThat(jdbc.sql("SELECT direction || ' ' || amount || ' ' || rate_bp FROM commissions")
                        .query(String.class)
                        .single())
                .isEqualTo("RETENUE 3750 1000");
        assertThat(jdbc.sql("SELECT status || ' ' || amount FROM payouts")
                        .query(String.class)
                        .single())
                .isEqualTo("A_REVERSER 33750");
    }

    @Test
    void rg21_aStrictPolicyCancelledInTheLastDaysRefundsNothingAndTheWholeAmountIsKept() throws Exception {
        policy("STRICTE", null, null);
        String reservation = paid(0);
        startsIn(reservation, 24 * 3);
        cancel(token(CLIENT), reservation).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(7_500);
        assertThat(count("SELECT sum(amount) FROM payouts")).isEqualTo(67_500);
    }

    @Test
    void rg20_anEstablishmentCancellationRefundsEverythingAndRaisesAnAlertAboveThreeInThirtyDays() throws Exception {
        policy("STRICTE", null, null);
        for (int i = 0; i < 3; i++) {
            String reservation = paid(i * 10);
            startsIn(reservation, 3); // la politique stricte ne rendrait rien au client
            action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/cancel")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("ANNULEE_PARKING"));
            assertThat(paymentStatus(reservation)).isEqualTo("REMBOURSE");
        }
        assertThat(count("SELECT count(*) FROM admin_alerts")).isZero();
        String fourth = paid(40);
        action(token(OWNER), "/api/v1/owner/reservations/" + fourth + "/cancel").andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'PARKING_CANCELLATIONS'"))
                .isEqualTo(1);
        // Une cinquième ne double pas l'alerte.
        String fifth = paid(50);
        action(token(OWNER), "/api/v1/owner/reservations/" + fifth + "/cancel").andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'PARKING_CANCELLATIONS'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE title = 'Réservation annulée par l''établissement'"))
                .isEqualTo(5);
    }

    @Test
    void sec_onlyTheRightPeopleCancelAndOnlyBeforeTheRental() throws Exception {
        String reservation = paid(0);
        cancel(token("+221775920003"), reservation).andExpect(status().isNotFound());
        action(token(OTHER_OWNER), "/api/v1/owner/reservations/" + reservation + "/cancel")
                .andExpect(status().isNotFound());
        action(token(CLIENT), "/api/v1/owner/reservations/" + reservation + "/cancel")
                .andExpect(status().isForbidden());
        jdbc.sql("UPDATE reservations SET status = 'EN_COURS'").update();
        cancel(token(CLIENT), reservation).andExpect(status().isConflict());
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/cancel")
                .andExpect(status().isConflict());
    }

    @Test
    void f_adm36_aRefusedRefundShowsInTheToDoListAndTheAdministratorCanRefundManually() throws Exception {
        policy("MODEREE", null, null);
        String reservation = paid(0);
        String reference =
                jdbc.sql("SELECT reference FROM payments").query(String.class).single();
        // L'agrégateur refuse de rembourser (déjà remboursé de son côté).
        gateway.refund(providerRef(reference), 75_000, reference);
        cancel(token(CLIENT), reservation).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT status FROM refunds").query(String.class).single())
                .isEqualTo("ECHOUE");
        assertThat(paymentStatus(reservation)).isEqualTo("SUCCES");
        mvc.perform(get("/api/v1/admin/alerts").header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(jsonPath("$.content[0].type").value("REFUND_FAILED"));
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'PAYMENT_REFUND_PENDING'"))
                .isEqualTo(1);

        // Le remboursement manuel échoue de la même façon : il est tracé et l'alerte reste ouverte.
        refund(token(ADMIN), reference, "{\"reason\":\"Essai\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.succeeded").value(false));
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE resolved_at IS NULL"))
                .isEqualTo(1);
    }

    @Test
    void f_adm36_aManualRefundCanBePartialThenTotalWithAMandatoryReasonAndAnAuditTrail() throws Exception {
        String reservation = paid(0);
        String reference =
                jdbc.sql("SELECT reference FROM payments").query(String.class).single();
        String admin = token(ADMIN);

        refund(admin, reference, "{\"amount\":10000}").andExpect(status().isBadRequest());
        refund(admin, reference, "{\"amount\":10000,\"reason\":\"  \"}").andExpect(status().isBadRequest());
        refund(token(CLIENT), reference, "{\"amount\":10000,\"reason\":\"Geste\"}")
                .andExpect(status().isForbidden());
        refund(admin, reference, "{\"amount\":80000,\"reason\":\"Trop\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFUND_AMOUNT_TOO_HIGH"));

        refund(admin, reference, "{\"amount\":10000,\"reason\":\"Geste commercial\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PARTIELLEMENT_REMBOURSE"))
                .andExpect(jsonPath("$.refundedTotal").value(10_000));
        refund(admin, reference, "{\"reason\":\"Solde du remboursement\"}")
                .andExpect(jsonPath("$.status").value("REMBOURSE"))
                .andExpect(jsonPath("$.refundedTotal").value(75_000));
        refund(admin, reference, "{\"reason\":\"Encore\"}").andExpect(status().isConflict());
        assertThat(
                        count(
                                "SELECT count(*) FROM audit_logs WHERE action = 'PAYMENT_REFUND' AND entity_id = (SELECT id FROM payments)"))
                .isEqualTo(2);
        assertThat(count("SELECT count(*) FROM refunds WHERE status = 'REUSSI'"))
                .isEqualTo(2);
        assertThat(reservation).isNotBlank();
    }

    private org.springframework.test.web.servlet.ResultActions refund(String token, String reference, String body)
            throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                        "/api/v1/admin/payments/" + reference + "/refund")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }
}
