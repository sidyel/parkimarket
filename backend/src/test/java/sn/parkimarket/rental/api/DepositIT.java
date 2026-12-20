package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;

/** 8.2, F-PRO-32, F-PRO-33 : la caution est enregistrée (reçue, rendue) et n'entre jamais dans la commission. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DepositIT extends MoneyIT {

    private String withDeposit(long amount) throws Exception {
        verifyIdentity();
        String reservation = paid(0);
        jdbc.sql("UPDATE reservations SET deposit_amount = :amount WHERE id = CAST(:id AS uuid)")
                .param("amount", amount)
                .param("id", reservation)
                .update();
        return reservation;
    }

    private long moneyMoved() {
        return count("SELECT coalesce(sum(amount), 0) FROM payments")
                + count("SELECT coalesce(sum(amount), 0) FROM commissions")
                + count("SELECT coalesce(sum(amount), 0) FROM payouts");
    }

    private String depositStatus(String reservation) {
        return jdbc.sql("SELECT deposit_status FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(String.class)
                .single();
    }

    @Test
    void s8_2_aReservationWithoutDepositHasNothingToReceive() throws Exception {
        String reservation = withDeposit(0);
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/deposit-received")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEPOSIT_NOT_APPLICABLE"));
    }

    @Test
    void s8_2_theDepositIsReceivedThenReturnedAndNeverTouchesTheMoney() throws Exception {
        String reservation = withDeposit(100_000);
        String base = "/api/v1/owner/reservations/" + reservation;

        // On ne rend pas ce qui n'a pas été reçu, ni avant la fin de la location.
        action(token(OWNER), base + "/deposit-returned").andExpect(status().isConflict());
        action(token(OTHER_OWNER), base + "/deposit-received").andExpect(status().isNotFound());
        action(token(CLIENT), base + "/deposit-received").andExpect(status().isForbidden());

        long beforeReceived = moneyMoved();
        action(token(OWNER), base + "/deposit-received")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.depositStatus").value("PERCUE"))
                .andExpect(jsonPath("$.depositAmount").value(100_000));
        assertThat(moneyMoved()).isEqualTo(beforeReceived); // la caution reçue n'a rien déplacé
        action(token(OWNER), base + "/deposit-received").andExpect(status().isConflict());
        action(token(OWNER), base + "/deposit-returned")
                .andExpect(status().isConflict()); // pas encore rendu le véhicule

        checkIn(token(OWNER), reservation).andExpect(status().isOk());
        // Le retour (check-out) rend la caution reçue, sans retenue quand il n'y a aucun frais. Il libère les fonds de
        // la location, mais la caution, elle, ne devient ni paiement, ni reversement.
        giveBack(token(OWNER), reservation).andExpect(status().isOk());
        assertThat(depositStatus(reservation)).isEqualTo("RENDUE");
        assertThat(count("SELECT count(*) FROM payments WHERE amount = 100000")).isZero();
        assertThat(count("SELECT count(*) FROM payouts WHERE amount = 100000")).isZero();
        action(token(OWNER), base + "/deposit-returned").andExpect(status().isConflict());

        assertThat(depositStatus(reservation)).isEqualTo("RENDUE");
        // 8.2 : ni paiement, ni commission, ni reversement n'a bougé à cause de la caution.
        assertThat(count("SELECT count(*) FROM commissions WHERE base_amount = 100000"))
                .isZero();
        // Le client voit l'état et en est prévenu.
        mvc.perform(get("/api/v1/me/reservations/" + reservation).header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.depositStatus").value("RENDUE"));
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'DEPOSIT_RETURNED'"))
                .isEqualTo(1);
    }

    @Test
    void fPro32_theDepositCanBeNotedWithTheCheckIn() throws Exception {
        String reservation = withDeposit(100_000);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                                "/api/v1/owner/reservations/" + reservation + "/check-in")
                        .file(new org.springframework.mock.web.MockMultipartFile(
                                "photos", "a.jpg", "image/jpeg", sn.parkimarket.common.image.TestImages.jpeg(100, 80)))
                        .param("mileage", "1")
                        .param("fuelLevel", "8")
                        .param("depositReceived", "true")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isBadRequest()); // 1 photo : rien n'est enregistré, la caution non plus
        assertThat(depositStatus(reservation)).isEqualTo("NON_PERCUE");

        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                        "/api/v1/owner/reservations/" + reservation + "/check-in")
                .param("mileage", "1")
                .param("fuelLevel", "8")
                .param("depositReceived", "true")
                .header(HttpHeaders.AUTHORIZATION, token(OWNER));
        for (int i = 0; i < 6; i++) {
            request.file(new org.springframework.mock.web.MockMultipartFile(
                    "photos", "p" + i + ".jpg", "image/jpeg", sn.parkimarket.common.image.TestImages.jpeg(100, 80)));
        }
        mvc.perform(request).andExpect(status().isOk());
        assertThat(depositStatus(reservation)).isEqualTo("PERCUE");
        assertThat(statusOf(reservation)).isEqualTo("EN_COURS");
    }
}
