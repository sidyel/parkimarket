package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.notification.application.EmailSender;

/** F-ADM-02, 8.4 : les alertes « À traiter », leur traitement avec note, la décision sur la commission et l'e-mail. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AdminAlertIT extends MoneyIT {

    private static final String UNBLOCK = "DEBLOQUER_COMMISSION";
    private static final String CANCEL = "ANNULER_COMMISSION";

    @MockitoBean
    private EmailSender email;

    @Autowired
    private AdminAlertService alerts;

    @Autowired
    private CommissionService commissions;

    @Autowired
    private TransactionTemplate transactions;

    @BeforeEach
    void adminAddress() {
        jdbc.sql("UPDATE users SET email = 'admin@example.sn', email_verified = true WHERE phone = :p")
                .param("p", ADMIN)
                .update();
    }

    /** Encaissement déclaré par l'établissement puis « Non » du client. */
    private void contest(String reservation, long amount) throws Exception {
        cash(token(OWNER), reservation, amount).andExpect(status().isOk());
        String reference = jdbc.sql("SELECT reference FROM payments WHERE status = 'ENCAISSE'")
                .query(String.class)
                .single();
        mvc.perform(post("/api/v1/me/payments/" + reference + "/cash-confirmation")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid\":false}"))
                .andExpect(status().isOk());
    }

    private UUID openAlert() {
        return jdbc.sql("SELECT id FROM admin_alerts WHERE resolved_at IS NULL")
                .query(UUID.class)
                .single();
    }

    private ResultActions handle(String phone, UUID id, String note, String decision) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("note", note);
        body.put("decision", decision);
        return mvc.perform(post("/api/v1/admin/alerts/" + id + "/handle")
                .header(HttpHeaders.AUTHORIZATION, token(phone))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    @Test
    void f_adm02_aDisputeIsListedWithItsReservationAndPaymentThenLeavesTheListOnceHandled() throws Exception {
        String reservation = reserve("ESPECES", 0);
        contest(reservation, 75_000);
        UUID alert = openAlert();
        String admin = token(ADMIN);
        String path = "/admin/reservations/" + reservation;

        mvc.perform(get("/api/v1/admin/alerts").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("CASH_PAYMENT_DISPUTED"))
                .andExpect(jsonPath("$.content[0].links[0].kind").value("RESERVATION"))
                .andExpect(jsonPath("$.content[0].links[0].path").value(path))
                .andExpect(jsonPath("$.content[0].links[1].kind").value("PAYMENT"));
        mvc.perform(get("/api/v1" + path).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[0].clientConfirmed").value(false))
                .andExpect(jsonPath("$.payments[0].receivedAmount").value(75_000));
        mvc.perform(get("/api/v1" + path).header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isForbidden());

        // Note obligatoire, décision obligatoire pour ce type, réservé à l'administrateur.
        handle(ADMIN, alert, "  ", UNBLOCK).andExpect(status().isBadRequest());
        handle(ADMIN, alert, "Reçu vérifié", null).andExpect(status().isBadRequest());
        handle(ADMIN, alert, "Reçu vérifié", "AUTRE").andExpect(status().isBadRequest());
        handle(OWNER, alert, "Reçu vérifié", UNBLOCK).andExpect(status().isForbidden());
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE resolved_at IS NULL"))
                .isEqualTo(1);

        handle(ADMIN, alert, "Reçu signé vu avec l'établissement", UNBLOCK).andExpect(status().isOk());

        mvc.perform(get("/api/v1/admin/alerts").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.content").isEmpty());
        mvc.perform(get("/api/v1/admin/alerts?resolved=true").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.content[0].id").value(alert.toString()))
                .andExpect(jsonPath("$.content[0].note").value("Reçu signé vu avec l'établissement"))
                .andExpect(jsonPath("$.content[0].decision").value(UNBLOCK));
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'ADMIN_ALERT_HANDLED' AND entity_id = '"
                        + alert + "'"))
                .isEqualTo(1);
        handle(ADMIN, alert, "Encore", UNBLOCK).andExpect(status().isConflict());
    }

    @Test
    void r8_4_unblockingMakesTheCommissionDueAgain() throws Exception {
        contest(reserve("ESPECES", 0), 75_000);
        assertThat(commissions.dueByOwner(owner).blocked()).isEqualTo(7_500);

        handle(ADMIN, openAlert(), "Encaissement confirmé", UNBLOCK).andExpect(status().isOk());

        assertThat(commissions.dueByOwner(owner).due()).isEqualTo(7_500);
        assertThat(commissions.dueByOwner(owner).blocked()).isZero();
    }

    @Test
    void r8_4_cancellingLeavesNothingDueNorBlocked() throws Exception {
        contest(reserve("ESPECES", 0), 75_000);

        handle(ADMIN, openAlert(), "L'établissement n'a rien reçu", CANCEL).andExpect(status().isOk());

        assertThat(commissions.dueByOwner(owner).due()).isZero();
        assertThat(commissions.dueByOwner(owner).blocked()).isZero();
        assertThat(count("SELECT count(*) FROM commissions WHERE status = 'ANNULEE'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM payments WHERE receipt_rejected_at IS NOT NULL"))
                .isEqualTo(1);
    }

    @Test
    void r8_4_aSettledCommissionIsNotCancelledAndTheAlertStaysOpen() throws Exception {
        contest(reserve("ESPECES", 0), 75_000);
        jdbc.sql("UPDATE commissions SET status = 'REGLEE'").update();

        handle(ADMIN, openAlert(), "Trop tard", CANCEL)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMISSION_ALREADY_SETTLED"));

        assertThat(count("SELECT count(*) FROM admin_alerts WHERE resolved_at IS NULL"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM payments WHERE receipt_rejected_at IS NOT NULL"))
                .isZero();
    }

    @Test
    void r8_3_inMixedModeARejectedBalanceIsLeftOutOfTheCommissionRetainedAtRelease() throws Exception {
        policy(null, true, 20);
        String reservation = reserve("MIXTE", 0);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-mixte-conteste"))));
        long deposit = count("SELECT amount FROM payments WHERE purpose = 'ACOMPTE'")
                - count("SELECT service_fee FROM reservations");
        contest(reservation, 60_000);
        handle(ADMIN, openAlert(), "Solde jamais versé", CANCEL).andExpect(status().isOk());

        verifyIdentity();
        String base = "/api/v1/owner/reservations/" + reservation;
        checkIn(token(OWNER), reservation).andExpect(status().isOk());
        giveBack(token(OWNER), reservation).andExpect(status().isOk());

        // Commission de 10 % sur l'acompte seul, et non sur acompte + solde déclaré.
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(deposit / 10);
        assertThat(count("SELECT sum(amount) FROM payouts")).isEqualTo(deposit - deposit / 10);
    }

    @Test
    void rg21_inMixedModeABalanceRejectedAfterTheReleaseRecalculatesTheCommissionAndTheReversal() throws Exception {
        policy(null, true, 20);
        String reservation = reserve("MIXTE", 0);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-mixte-apres"))));
        long deposit = count("SELECT amount FROM payments WHERE purpose = 'ACOMPTE'")
                - count("SELECT service_fee FROM reservations");
        contest(reservation, 60_000);
        verifyIdentity();
        checkIn(token(OWNER), reservation).andExpect(status().isOk());
        giveBack(token(OWNER), reservation).andExpect(status().isOk());

        // Libération faite avec le solde déclaré : commission de 10 % sur 75 000, retenue sur l'acompte.
        long total = deposit + 60_000;
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(Math.min(deposit, total / 10));
        assertThat(count("SELECT sum(amount) FROM payouts")).isEqualTo(deposit - Math.min(deposit, total / 10));

        // L'administrateur juge ensuite que le solde n'a jamais été versé.
        UUID contested = jdbc.sql(
                        "SELECT id FROM admin_alerts WHERE type = 'CASH_PAYMENT_DISPUTED'" + " AND resolved_at IS NULL")
                .query(UUID.class)
                .single();
        handle(ADMIN, contested, "Solde jamais versé", CANCEL).andExpect(status().isOk());

        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(deposit / 10);
        assertThat(count("SELECT sum(amount) FROM payouts")).isEqualTo(deposit - deposit / 10);
    }

    @Test
    void f_adm02_everyKindOfAlertIsListedWithItsLink() throws Exception {
        String reservation = reserve("ESPECES", 0);
        transactions.executeWithoutResult(tx -> {
            alerts.open("PARKING_CANCELLATIONS", "PARKING", parking, parking, "Annulations répétées");
            alerts.open("PAYOUT_DETAILS_MISSING", "USER", owner, parking, "Coordonnées manquantes");
            alerts.open(
                    "REFUND_FAILED",
                    "PAYMENT",
                    jdbc.sql("SELECT id FROM payments").query(UUID.class).single(),
                    parking,
                    "Remboursement refusé");
        });
        mvc.perform(get("/api/v1/admin/alerts").header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(jsonPath("$.content.length()").value(3))
                .andExpect(jsonPath("$.content[?(@.type == 'PARKING_CANCELLATIONS')].links[0].path")
                        .value("/admin/etablissements/" + parking))
                .andExpect(jsonPath("$.content[?(@.type == 'PAYOUT_DETAILS_MISSING')].links[0].path")
                        .value("/admin/finances/" + owner))
                .andExpect(jsonPath("$.content[?(@.type == 'REFUND_FAILED')].links[0].path")
                        .value("/admin/reservations/" + reservation));
    }

    @Test
    void f_adm02_administratorsGetOneEmailPerNewAlertAndNoneForARepeatOrARollback() {
        transactions.executeWithoutResult(
                tx -> alerts.open("PARKING_CANCELLATIONS", "PARKING", parking, parking, "Une"));
        transactions.executeWithoutResult(
                tx -> alerts.open("PARKING_CANCELLATIONS", "PARKING", parking, parking, "La même"));
        verify(email, times(1)).send(eq("admin@example.sn"), contains("annulations répétées"), contains("a-traiter"));

        transactions.executeWithoutResult(tx -> {
            alerts.open("PAYOUT_DETAILS_MISSING", "USER", owner, parking, "Annulée avec sa transaction");
            tx.setRollbackOnly();
        });
        verify(email, never()).send(any(), contains("coordonnées"), any());
    }
}
