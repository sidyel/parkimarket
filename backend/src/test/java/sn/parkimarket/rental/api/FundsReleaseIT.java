package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.rental.application.FundsReleaseService;

/** 8.3, 8.7, F-PRO-06, F-PRO-62, F-ADM-32, RG-14, RG-21 : libération des fonds, reversements et soldes. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class FundsReleaseIT extends MoneyIT {

    @Autowired
    private FundsReleaseService funds;

    private String handOver(String reservation) throws Exception {
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/handover")
                .andExpect(status().isOk());
        return reservation;
    }

    private void giveBack(String reservation) throws Exception {
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/return")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TERMINEE"));
    }

    private org.springframework.test.web.servlet.ResultActions balance() throws Exception {
        return mvc.perform(get("/api/v1/owner/balance").header(HttpHeaders.AUTHORIZATION, token(OWNER)));
    }

    @Test
    void s8_3_securePaymentFundsAreBlockedThenReleasedAtTheReturn() throws Exception {
        verifyIdentity();
        String reservation = paid(0);
        assertThat(count("SELECT count(*) FROM payouts")).isZero();
        mvc.perform(get("/api/v1/me/reservations/" + reservation).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.fundsState").value("BLOQUES"));

        handOver(reservation);
        assertThat(count("SELECT count(*) FROM payouts")).isZero();
        giveBack(reservation);

        // Le client a payé 75 000 : la plateforme garde 7 500 et reverse 67 500.
        assertThat(jdbc.sql("SELECT status || ' ' || amount FROM payouts")
                        .query(String.class)
                        .single())
                .isEqualTo("A_REVERSER 67500");
        assertThat(jdbc.sql("SELECT direction || ' ' || status || ' ' || amount FROM commissions")
                        .query(String.class)
                        .single())
                .isEqualTo("RETENUE REGLEE 7500");
        balance()
                .andExpect(jsonPath("$.platformOwes").value(67_500))
                .andExpect(jsonPath("$.ownerOwes").value(0))
                .andExpect(jsonPath("$.net").value(67_500));
        mvc.perform(get("/api/v1/me/reservations/" + reservation).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(jsonPath("$.fundsState").value("LIBERES"));
        assertThat(funds.releaseOverdue()).isZero();
        assertThat(count("SELECT count(*) FROM payouts")).isEqualTo(1);
    }

    @Test
    void s8_3_cashPaymentMakesTheOwnerOweTheCommission() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        balance()
                .andExpect(jsonPath("$.platformOwes").value(0))
                .andExpect(jsonPath("$.ownerOwes").value(7_500))
                .andExpect(jsonPath("$.net").value(-7_500));
    }

    @Test
    void s8_3_aDepositPaidOnlineCoversTheCommissionAndTheBalanceIsPaidInCash() throws Exception {
        verifyIdentity();
        policy("SOUPLE", null, 20);
        String reservation = reserve("MIXTE", 0);
        assertThat(count("SELECT online_amount FROM reservations")).isEqualTo(15_000);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-fonds-001"))));
        cash(token(OWNER), reservation, 60_000).andExpect(status().isOk());
        handOver(reservation);
        giveBack(reservation);

        // 15 000 en ligne et 60 000 en espèces : 7 500 retenus sur l'acompte, 7 500 reversés, rien dû par
        // l'établissement.
        assertThat(jdbc.sql("SELECT amount FROM payouts").query(Long.class).single())
                .isEqualTo(7_500);
        assertThat(count("SELECT amount FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(7_500);
        assertThat(count("SELECT count(*) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isZero();
        balance()
                .andExpect(jsonPath("$.platformOwes").value(7_500))
                .andExpect(jsonPath("$.ownerOwes").value(0));
    }

    @Test
    void rg21_theCommissionFollowsWhatTheEstablishmentKeepsAfterARefund() throws Exception {
        verifyIdentity();
        String reservation = paid(0);
        String reference =
                jdbc.sql("SELECT reference FROM payments").query(String.class).single();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                "/api/v1/admin/payments/" + reference + "/refund")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10000,\"reason\":\"Geste commercial\"}"))
                .andExpect(status().isOk());
        handOver(reservation);
        giveBack(reservation);
        // L'établissement garde 65 000 : commission de 6 500, reversement de 58 500.
        assertThat(count("SELECT amount FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(6_500);
        assertThat(count("SELECT amount FROM payouts")).isEqualTo(58_500);
    }

    @Test
    void rg14_theVehicleIsNotHandedOverWithoutAValidatedIdentityUnlessTheRentalHasADriver() throws Exception {
        String reservation = paid(0);
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/handover")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDENTITY_NOT_VERIFIED"));
        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
        action(token(OTHER_OWNER), "/api/v1/owner/reservations/" + reservation + "/handover")
                .andExpect(status().isNotFound());

        // Avec chauffeur, aucune pièce n'est demandée.
        jdbc.sql("UPDATE reservations SET with_chauffeur = true").update();
        handOver(reservation);
        assertThat(statusOf(reservation)).isEqualTo("EN_COURS");
        // On ne rend pas deux fois, ni avant d'avoir remis.
        giveBack(reservation);
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/return")
                .andExpect(status().isConflict());
    }

    @Test
    void s8_7_fundsAreReleasedAutomatically48HoursAfterTheScheduledEnd() throws Exception {
        verifyIdentity();
        String reservation = handOver(paid(0));
        jdbc.sql(
                        "UPDATE reservations SET start_at = now() - interval '5 days', end_at = now() - interval '47 hours', auto_release_at = now() + interval '1 hour'")
                .update();
        assertThat(funds.releaseOverdue()).isZero();
        jdbc.sql("UPDATE reservations SET auto_release_at = now() - interval '1 hour'")
                .update();
        assertThat(funds.releaseOverdue()).isEqualTo(1);
        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
        assertThat(count("SELECT amount FROM payouts")).isEqualTo(67_500);
        assertThat(funds.releaseOverdue()).isZero();
        assertThat(count("SELECT count(*) FROM payouts")).isEqualTo(1);
    }

    @Test
    void s8_7_aDisputeKeepsTheFundsBlocked() throws Exception {
        verifyIdentity();
        handOver(paid(0));
        jdbc.sql("UPDATE reservations SET status = 'EN_LITIGE', start_at = now() - interval '9 days',"
                        + " end_at = now() - interval '5 days', auto_release_at = now() - interval '3 days'")
                .update();
        assertThat(funds.releaseOverdue()).isZero();
        assertThat(count("SELECT count(*) FROM payouts")).isZero();
    }

    @Test
    void s8_7_aLongRentalReleasesHalfADayAfterTheHandOverThenTheRest() throws Exception {
        verifyIdentity();
        String reservation = reserve("EN_LIGNE", 0);
        // 10 jours : 250 000 FCFA, commission de 25 000.
        jdbc.sql("UPDATE reservations SET end_at = start_at + interval '10 days', days = 10")
                .update();
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-fonds-002"))));
        handOver(reservation);
        assertThat(funds.releaseFirstHalves()).isZero();

        jdbc.sql("UPDATE reservations SET first_release_at = now() - interval '1 hour'")
                .update();
        long total = count("SELECT total_amount FROM reservations");
        assertThat(funds.releaseFirstHalves()).isEqualTo(1);
        long commission = total / 10;
        assertThat(count("SELECT sum(amount) FROM payouts")).isEqualTo((total - commission) / 2);
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(commission / 2);
        assertThat(funds.releaseFirstHalves()).isZero();

        giveBack(reservation);
        assertThat(count("SELECT sum(amount) FROM payouts")).isEqualTo(total - commission);
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(commission);
    }

    @Test
    void f_pro06_missingPayoutDetailsAlertTheAdministratorButNeverBlock() throws Exception {
        verifyIdentity();
        String reservation = handOver(paid(0));
        giveBack(reservation);
        assertThat(count("SELECT count(*) FROM payouts")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'PAYOUT_DETAILS_MISSING'"))
                .isEqualTo(1);

        String owner = token(OWNER);
        mvc.perform(get("/api/v1/owner/payout-account").header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isOk());
        mvc.perform(put("/api/v1/owner/payout-account")
                        .header(HttpHeaders.AUTHORIZATION, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"CHEQUE\",\"account\":\"1\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(put("/api/v1/owner/payout-account")
                        .header(HttpHeaders.AUTHORIZATION, owner)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"method\":\"WAVE\",\"account\":\"+221770000000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.method").value("WAVE"));
        assertThat(
                        count(
                                "SELECT count(*) FROM admin_alerts WHERE type = 'PAYOUT_DETAILS_MISSING' AND resolved_at IS NULL"))
                .isZero();
    }

    @Test
    void f_adm32_theAdministratorSeesTheBalanceOfEveryOwnerWithSomethingOpen() throws Exception {
        verifyIdentity();
        giveBack(handOver(paid(0)));
        cash(token(OWNER), reserve("ESPECES", 10), 75_000).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/balances").header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ownerName").value("Awa Diop"))
                .andExpect(jsonPath("$[0].platformOwes").value(67_500))
                .andExpect(jsonPath("$[0].ownerOwes").value(7_500))
                .andExpect(jsonPath("$[0].net").value(60_000))
                .andExpect(jsonPath("$[0].oldestDebt").isNotEmpty());
        mvc.perform(get("/api/v1/admin/balances").header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isForbidden());
    }
}
