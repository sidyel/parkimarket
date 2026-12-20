package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;

/**
 * RG-21, RG-22 : annulation d'une réservation dont le paiement direct est déjà encaissé. L'établissement rend les
 * espèces ; la commission suit ce qu'il garde : annulée si elle est à régler, crédit au règlement suivant si elle est
 * déjà réglée.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CashCancellationIT extends MoneyIT {

    private String collected() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        return reservation;
    }

    private void cancel(String reservation) throws Exception {
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/cancel")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ANNULEE_PARKING"));
    }

    @Test
    void rg21_theClientCannotCancelACollectedPaymentButTheParkingCan() throws Exception {
        String reservation = collected();
        action(token(CLIENT), "/api/v1/me/reservations/" + reservation + "/cancel")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANCEL_AFTER_COLLECTION"));
        cancel(reservation);
    }

    @Test
    void rg21_cancellingAfterTheCashWasCollectedCancelsTheCommissionDueAndWarnsEveryone() throws Exception {
        String reservation = collected();
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE status = 'A_REGLER'"))
                .isEqualTo(7_500);

        cancel(reservation);

        assertThat(count("SELECT count(*) FROM commissions WHERE status = 'ANNULEE'"))
                .isEqualTo(1);
        assertThat(count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE status = 'A_REGLER'"))
                .isZero();
        // Les espèces rendues ne comptent plus parmi les sommes reçues.
        assertThat(count("SELECT count(*) FROM payments WHERE receipt_rejected_at IS NOT NULL"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'CASH_TO_RETURN'"))
                .isEqualTo(1);
        // La plateforme ne voit pas les espèces rendues : un administrateur en est averti.
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'CASH_CANCELLED' AND resolved_at IS NULL"))
                .isEqualTo(1);
    }

    @Test
    void rg21_aCommissionAlreadySettledBecomesACreditForTheNextSettlement() throws Exception {
        String reservation = collected();
        jdbc.sql("UPDATE commissions SET status = 'REGLEE'").update();

        cancel(reservation);

        assertThat(count("SELECT count(*) FROM commissions WHERE kind = 'AJUSTEMENT' AND amount = -7500"
                        + " AND status = 'A_REGLER' AND direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isEqualTo(1);
        // Le crédit vient en déduction de ce que l'établissement doit : il n'y a plus rien de dû, la plateforme
        // doit même 7 500 FCFA.
        mvcAdminBalance();
    }

    private void mvcAdminBalance() throws Exception {
        long owed = count("SELECT coalesce(sum(amount), 0) FROM commissions"
                + " WHERE direction = 'DUE_PAR_PROPRIETAIRE' AND status = 'A_REGLER'");
        assertThat(owed).isEqualTo(-7_500);
    }

    @Test
    void rg22_aCancelledCashReservationNeverCollectedCreatesNoCommission() throws Exception {
        String reservation = reserve("ESPECES", 0);
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/cancel")
                .andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'CASH_CANCELLED'"))
                .isZero();
    }
}
