package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;

/** F-ADM-01, F-ADM-30, F-ADM-50, F-ADM-53 : ce que voit et règle l'administrateur. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class AdminOverviewIT extends MoneyIT {

    private ResultActions as(String phone, String path) throws Exception {
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token(phone)));
    }

    private ResultActions change(String body) throws Exception {
        return mvc.perform(put("/api/v1/admin/settings")
                .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    /** Une location en ligne de 75 000 remboursée de 10 000, et une location payée au guichet. */
    private void twoTransactions() throws Exception {
        paid(0);
        String reference =
                jdbc.sql("SELECT reference FROM payments").query(String.class).single();
        mvc.perform(post("/api/v1/admin/payments/" + reference + "/refund")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"amount\":10000,\"reason\":\"Geste commercial\"}"))
                .andExpect(status().isOk());
        cash(token(OWNER), reserve("ESPECES", 10), 75_000).andExpect(status().isOk());
    }

    @Test
    void fAdm30_listsEveryTransactionWithItsParkingClientAndRefunds() throws Exception {
        twoTransactions();
        as(ADMIN, "/api/v1/admin/transactions")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.items[0].mode").value("ESPECES"))
                .andExpect(jsonPath("$.items[0].status").value("ENCAISSE"))
                .andExpect(jsonPath("$.items[0].receivedAmount").value(75_000))
                .andExpect(jsonPath("$.items[1].mode").value("EN_LIGNE"))
                .andExpect(jsonPath("$.items[1].refundedAmount").value(10_000))
                .andExpect(jsonPath("$.items[1].clientName").isNotEmpty())
                .andExpect(jsonPath("$.items[1].parkingName").isNotEmpty());
    }

    @Test
    void fAdm30_filtersByParkingPeriodTypeModeAndStatus() throws Exception {
        twoTransactions();
        String base = "/api/v1/admin/transactions?";
        as(ADMIN, base + "mode=ESPECES").andExpect(jsonPath("$.total").value(1));
        as(ADMIN, base + "status=PARTIELLEMENT_REMBOURSE")
                .andExpect(jsonPath("$.total").value(1));
        as(ADMIN, base + "type=VENTE").andExpect(jsonPath("$.total").value(0));
        as(ADMIN, base + "parkingId=" + parking).andExpect(jsonPath("$.total").value(2));
        as(ADMIN, base + "parkingId=" + java.util.UUID.randomUUID())
                .andExpect(jsonPath("$.total").value(0));
        jdbc.sql("UPDATE payments SET created_at = '2020-03-15T23:30:00Z' WHERE mode = 'ESPECES'")
                .update();
        // Les deux bornes sont des jours de Dakar, inclus.
        as(ADMIN, base + "from=2020-03-15&to=2020-03-15")
                .andExpect(jsonPath("$.total").value(1));
        as(ADMIN, base + "from=2020-03-16&to=2020-03-31")
                .andExpect(jsonPath("$.total").value(0));
        as(ADMIN, base + "from=2020-03-16&to=2020-03-15").andExpect(status().isBadRequest());
    }

    @Test
    void fAdm30_theExportReturnsAllFilteredLinesAndIsAudited() throws Exception {
        twoTransactions();
        mvc.perform(post("/api/v1/admin/transactions/export?mode=EN_LIGNE")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].mode").value("EN_LIGNE"));
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'TRANSACTIONS_EXPORTED'"
                        + " AND after->>'mode' = 'EN_LIGNE' AND after->>'rows' = '1'"))
                .isPositive();
    }

    @Test
    void sec03_onlyTheAdministratorReachesTransactionsAndIndicators() throws Exception {
        for (String phone : new String[] {CLIENT, OWNER}) {
            as(phone, "/api/v1/admin/transactions").andExpect(status().isForbidden());
            as(phone, "/api/v1/admin/dashboard").andExpect(status().isForbidden());
            mvc.perform(post("/api/v1/admin/transactions/export").header(HttpHeaders.AUTHORIZATION, token(phone)))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/admin/transactions")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/dashboard")).andExpect(status().isUnauthorized());
    }

    @Test
    void fAdm01_theIndicatorsSeparateOnlineAndDirectAndCountTheMonth() throws Exception {
        twoTransactions();
        long earned = count("SELECT sum(amount) FROM commissions WHERE status <> 'ANNULEE'");
        as(ADMIN, "/api/v1/admin/dashboard")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.onlineVolume").value(65_000))
                .andExpect(jsonPath("$.cashVolume").value(75_000))
                .andExpect(jsonPath("$.commissionsEarned").value(earned))
                .andExpect(jsonPath("$.cashCommissionsUnsettled")
                        .value(count("SELECT sum(amount) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'")))
                .andExpect(jsonPath("$.activeParkings").value(1))
                .andExpect(jsonPath("$.publishedListings").value(1))
                .andExpect(jsonPath("$.reservations").value(2))
                .andExpect(jsonPath("$.newClients").value(1));
    }

    @Test
    void fAdm01_anotherMonthHasItsOwnFigures() throws Exception {
        twoTransactions();
        as(ADMIN, "/api/v1/admin/dashboard?month=2020-01")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.month").value("2020-01"))
                .andExpect(jsonPath("$.onlineVolume").value(0))
                .andExpect(jsonPath("$.cashVolume").value(0))
                .andExpect(jsonPath("$.commissionsEarned").value(0))
                .andExpect(jsonPath("$.reservations").value(0))
                .andExpect(jsonPath("$.newClients").value(0))
                // L'état du moment ne dépend pas du mois.
                .andExpect(jsonPath("$.activeParkings").value(1));
    }

    @Test
    void fAdm50_theSettingsOfTheSpecificationExist() throws Exception {
        for (String key : new String[] {
            "sale.hold_hours",
            "sale.max_hold_hours",
            "rental.confirmation_hours",
            "finance.cash_debt_reminder_days",
            "finance.cash_debt_max_amount",
            "finance.cash_debt_max_days",
            "cancellation.souple.window_hours",
            "cancellation.moderee.before_percent",
            "cancellation.stricte.after_percent"
        }) {
            assertThat(count("SELECT count(*) FROM settings WHERE key = '" + key + "'"))
                    .as(key)
                    .isEqualTo(1);
        }
    }

    @Test
    void fAdm50_aPercentageAbove100OrAnUnknownPolicyIsRefused() throws Exception {
        change("{\"cancellation.souple.after_percent\":\"150\"}").andExpect(status().isBadRequest());
        change("{\"rental.default_cancellation_policy\":\"GENEREUSE\"}").andExpect(status().isBadRequest());
        assertThat(jdbc.sql("SELECT value FROM settings WHERE key = 'cancellation.souple.after_percent'")
                        .query(String.class)
                        .single())
                .isEqualTo("50");
    }

    @Test
    void fAdm53_aSettingChangeShowsWhoBeforeAndAfter() throws Exception {
        change("{\"sale.hold_hours\":\"48\"}").andExpect(status().isOk());
        try {
            as(ADMIN, "/api/v1/admin/audit-logs?action=SETTING_UPDATED&size=1")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.items[0].actorName").isNotEmpty())
                    .andExpect(jsonPath("$.items[0].before.value").value("72"))
                    .andExpect(jsonPath("$.items[0].after.value").value("48"));
        } finally {
            jdbc.sql("UPDATE settings SET value = '72' WHERE key = 'sale.hold_hours'")
                    .update();
        }
    }
}
