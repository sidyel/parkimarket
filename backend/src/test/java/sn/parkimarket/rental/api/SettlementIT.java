package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;

/** 16.4 « Règlement avec compensation », F-ADM-33, F-ADM-34, F-PRO-63 : règlements, sens, correction. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SettlementIT extends MoneyIT {

    /** La plateforme doit 67 500 (paiement en ligne rendu) et le propriétaire doit 22 500 (espèces de 225 000). */
    private void compensationCase() throws Exception {
        verifyIdentity();
        String online = paid(0);
        action(token(OWNER), "/api/v1/owner/reservations/" + online + "/handover")
                .andExpect(status().isOk());
        action(token(OWNER), "/api/v1/owner/reservations/" + online + "/return").andExpect(status().isOk());
        cash(token(OWNER), reserve("ESPECES", 10), 225_000).andExpect(status().isOk());
    }

    private ResultActions settle(String json) throws Exception {
        return mvc.perform(post("/api/v1/admin/owners/" + owner + "/settlements")
                .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json));
    }

    @Test
    void s16_4_aSingleSettlementCompensatesTheCashDebtWithTheOnlinePayoutsAndSettlesEverything() throws Exception {
        compensationCase();
        mvc.perform(get("/api/v1/admin/owners/" + owner + "/settlement-preview")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(jsonPath("$.platformOwes").value(67_500))
                .andExpect(jsonPath("$.ownerOwes").value(22_500))
                .andExpect(jsonPath("$.net").value(45_000))
                .andExpect(jsonPath("$.direction").value("PLATEFORME_VERSE"))
                .andExpect(jsonPath("$.amount").value(45_000));

        settle(
                        "{\"direction\":\"PLATEFORME_VERSE\",\"amount\":45000,\"method\":\"VIREMENT\",\"reference\":\"VIR-001\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.amount").value(45_000))
                .andExpect(jsonPath("$.platformOwed").value(67_500))
                .andExpect(jsonPath("$.ownerOwed").value(22_500));

        // Tout passe à REGLEE et REVERSE : les deux soldes sont à zéro.
        assertThat(jdbc.sql("SELECT status FROM payouts").query(String.class).single())
                .isEqualTo("REVERSE");
        assertThat(
                        count(
                                "SELECT count(*) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE' AND status = 'REGLEE'"))
                .isEqualTo(1);
        mvc.perform(get("/api/v1/owner/balance").header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(jsonPath("$.platformOwes").value(0))
                .andExpect(jsonPath("$.ownerOwes").value(0))
                .andExpect(jsonPath("$.net").value(0));
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'SETTLEMENT_RECORDED'"))
                .isGreaterThanOrEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'SETTLEMENT_RECORDED'"))
                .isEqualTo(1);
        mvc.perform(get("/api/v1/owner/settlements").header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(jsonPath("$[0].reference").value("VIR-001"));
        // Rien d'autre à régler.
        settle("{\"direction\":\"PLATEFORME_VERSE\",\"amount\":0,\"method\":\"VIREMENT\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTHING_TO_SETTLE"));
    }

    @Test
    void f_adm33_theDirectionAndTheAmountMustMatchTheNetBalance() throws Exception {
        compensationCase();
        settle("{\"direction\":\"PLATEFORME_VERSE\",\"amount\":67500,\"method\":\"VIREMENT\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SETTLEMENT_MISMATCH"));
        settle("{\"direction\":\"PROPRIETAIRE_VERSE\",\"amount\":45000,\"method\":\"VIREMENT\"}")
                .andExpect(status().isConflict());
        // Direction, montant et moyen sont obligatoires.
        settle("{\"direction\":\"PLATEFORME_VERSE\",\"amount\":45000}").andExpect(status().isBadRequest());
        settle("{\"amount\":45000,\"method\":\"WAVE\"}").andExpect(status().isBadRequest());
        settle("{\"direction\":\"PLATEFORME_VERSE\",\"method\":\"WAVE\"}").andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM settlements")).isZero();
        assertThat(count("SELECT count(*) FROM payouts WHERE status = 'A_REVERSER'"))
                .isEqualTo(1);
        mvc.perform(post("/api/v1/admin/owners/" + owner + "/settlements")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"direction\":\"PLATEFORME_VERSE\",\"amount\":45000,\"method\":\"WAVE\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void f_adm33_theOwnerPaysWhenHeOwesMoreThanThePlatform() throws Exception {
        cash(token(OWNER), reserve("ESPECES", 0), 75_000).andExpect(status().isOk());
        settle("{\"direction\":\"PROPRIETAIRE_VERSE\",\"amount\":7500,\"method\":\"WAVE\",\"note\":\"Wave du 16/12\"}")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.direction").value("PROPRIETAIRE_VERSE"));
        assertThat(count("SELECT count(*) FROM commissions WHERE status = 'REGLEE'"))
                .isEqualTo(1);
    }

    @Test
    void r8_4_aCommissionContestedByTheClientIsNotSettled() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        String reference =
                jdbc.sql("SELECT reference FROM payments").query(String.class).single();
        mvc.perform(post("/api/v1/me/payments/" + reference + "/cash-confirmation")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"paid\":false}"))
                .andExpect(status().isOk());
        settle("{\"direction\":\"PROPRIETAIRE_VERSE\",\"amount\":0,\"method\":\"COMPENSATION\"}")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTHING_TO_SETTLE"));
    }

    @Test
    void f_adm33_aRecordedSettlementNeverChangesAndAMistakeIsCorrectedByAReverseSettlement() throws Exception {
        compensationCase();
        String body = settle("{\"direction\":\"PLATEFORME_VERSE\",\"amount\":45000,\"method\":\"VIREMENT\"}")
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String settlement = json.readTree(body).get("id").asString();

        // La base refuse toute modification ou suppression.
        assertThatThrownBy(() -> jdbc.sql("UPDATE settlements SET amount = 1").update())
                .hasMessageContaining("ne se modifie pas");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM settlements").update())
                .hasMessageContaining("ne se modifie pas");

        mvc.perform(post("/api/v1/admin/settlements/" + settlement + "/reverse")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\" \"}"))
                .andExpect(status().isBadRequest());
        reverse(settlement, "Virement non reçu")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.direction").value("PROPRIETAIRE_VERSE"))
                .andExpect(jsonPath("$.amount").value(45_000))
                .andExpect(jsonPath("$.reversesSettlementId").value(settlement));

        // Les soldes sont rouverts, l'original est inchangé, et on ne corrige pas deux fois.
        mvc.perform(get("/api/v1/owner/balance").header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(jsonPath("$.platformOwes").value(67_500))
                .andExpect(jsonPath("$.ownerOwes").value(22_500));
        assertThat(count("SELECT amount FROM settlements WHERE id = CAST('" + settlement + "' AS uuid)"))
                .isEqualTo(45_000);
        reverse(settlement, "Encore").andExpect(status().isConflict());
        mvc.perform(get("/api/v1/admin/owners/" + owner + "/settlements")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(jsonPath("$[1].reversed").value(true));
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'SETTLEMENT_REVERSED'"))
                .isGreaterThanOrEqualTo(1);

        // Une fois corrigé, on peut régler de nouveau, avec le bon moyen.
        settle("{\"direction\":\"PLATEFORME_VERSE\",\"amount\":45000,\"method\":\"WAVE\"}")
                .andExpect(status().isCreated());
    }

    private ResultActions reverse(String settlement, String reason) throws Exception {
        return mvc.perform(post("/api/v1/admin/settlements/" + settlement + "/reverse")
                .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"" + reason + "\"}"));
    }
}
