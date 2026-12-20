package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.finance.application.CashBlockService;

/**
 * F-ADM-35, 13.2 : le paiement direct est coupé au-delà d'un plafond de dette ou d'une ancienneté (réglages) ; les
 * réservations en espèces déjà confirmées restent ; le message « Blocage des espèces » part une seule fois.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CashBlockIT extends MoneyIT {

    @Autowired
    private CashBlockService blocks;

    @AfterEach
    void restoreSettings() {
        jdbc.sql("UPDATE settings SET value = '200000' WHERE key = 'finance.cash_debt_max_amount'")
                .update();
        jdbc.sql("UPDATE settings SET value = '30' WHERE key = 'finance.cash_debt_max_days'")
                .update();
    }

    /** Une réservation en espèces de 225 000 FCFA encaissée : 22 500 FCFA de commission due. */
    private String debtOf22500() throws Exception {
        verifyIdentity();
        String cash = reserve("ESPECES", 10);
        cash(token(OWNER), cash, 225_000).andExpect(status().isOk());
        return cash;
    }

    private long notices(String type) {
        return count("SELECT count(*) FROM notifications WHERE type = '" + type + "'");
    }

    @Test
    void fAdm35_belowTheCeilingNothingIsBlocked() throws Exception {
        debtOf22500();
        assertThat(blocks.isBlocked(parking)).isFalse();
        assertThat(blocks.refresh()).isZero();
        book(token(CLIENT), "ESPECES", 20).andExpect(status().isCreated());
    }

    @Test
    void fAdm35_aDebtOverTheAmountCeilingRefusesNewCashReservationsButKeepsTheConfirmedOnes() throws Exception {
        String confirmed = reserve("ESPECES", 30);
        debtOf22500();
        jdbc.sql("UPDATE settings SET value = '20000' WHERE key = 'finance.cash_debt_max_amount'")
                .update();

        assertThat(blocks.isBlocked(parking)).isTrue();
        book(token(CLIENT), "ESPECES", 40)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_BLOCKED"));
        // Le paiement en ligne n'est pas touché.
        paid(50);
        // La réservation déjà acceptée garde son encaissement.
        cash(token(OWNER), confirmed, 225_000).andExpect(status().isOk());
        // L'aperçu ne propose plus le paiement direct.
        mvc.perform(get("/api/v1/owner/balance").header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cashBlocked").value(true));
    }

    @Test
    void fAdm35_anOldDebtBlocksToo() throws Exception {
        debtOf22500();
        jdbc.sql("UPDATE settings SET value = '1' WHERE key = 'finance.cash_debt_max_days'")
                .update();
        assertThat(blocks.isBlocked(parking)).isFalse();
        jdbc.sql("UPDATE commissions SET created_at = now() - interval '2 days'")
                .update();
        assertThat(blocks.isBlocked(parking)).isTrue();
        book(token(CLIENT), "ESPECES", 40)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_BLOCKED"));
    }

    @Test
    void fAdm35_theOwnerIsNotifiedOnceOfTheBlockAndOnceOfTheLift() throws Exception {
        debtOf22500();
        jdbc.sql("UPDATE settings SET value = '20000' WHERE key = 'finance.cash_debt_max_amount'")
                .update();

        assertThat(blocks.refresh()).isEqualTo(1);
        assertThat(notices("CASH_BLOCKED")).isEqualTo(1);
        assertThat(blocks.refresh()).isZero();
        assertThat(notices("CASH_BLOCKED")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM cash_blocks")).isEqualTo(1);

        // Le règlement de la dette rétablit le paiement direct.
        mvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(
                                        "/api/v1/admin/owners/" + owner + "/settlements")
                                .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"direction\":\"PROPRIETAIRE_VERSE\",\"amount\":22500,\"method\":\"VIREMENT\",\"reference\":\"V1\"}"))
                .andExpect(status().isCreated());
        assertThat(blocks.isBlocked(parking)).isFalse();
        assertThat(notices("CASH_UNBLOCKED")).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM cash_blocks")).isZero();
        book(token(CLIENT), "ESPECES", 40).andExpect(status().isCreated());
    }
}
