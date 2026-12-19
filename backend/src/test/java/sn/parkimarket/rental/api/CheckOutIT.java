package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.image.TestImages;

/**
 * F-PRO-33, RG-15 à RG-17 : retour du véhicule, frais et règlement. Conditions figées sur la réservation : 25 000 par
 * jour, 3 jours, 200 km par jour et 100 FCFA le km en plus, 2 000 FCFA le huitième de carburant. Départ à 45 200 km et
 * 6/8. Retour 125 minutes en retard (3 heures entamées), 750 km de plus, 3/8, dégâts de 40 000 FCFA : retard 9 375,
 * km 15 000, carburant 6 000 (frais à commission : 30 375) et dégâts 40 000 (sans commission), 70 375 au total.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CheckOutIT extends MoneyIT {

    private static final long COMMISSIONABLE = 30_375;
    private static final long TOTAL = 70_375;

    /** Location en cours : remise faite par l'état des lieux, conditions de retour figées, caution notée si demandée. */
    private String running(long deposit, boolean depositReceived) throws Exception {
        verifyIdentity();
        String reservation = paid(0);
        jdbc.sql("UPDATE reservations SET daily_price = 25000, km_included_per_day = 200, extra_km_price = 100,"
                        + " fuel_eighth_price = 2000, deposit_amount = :deposit WHERE id = CAST(:id AS uuid)")
                .param("deposit", deposit)
                .param("id", reservation)
                .update();
        checkIn(token(OWNER), reservation).andExpect(status().isOk());
        if (depositReceived) {
            action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/deposit-received")
                    .andExpect(status().isOk());
        }
        // Le retour a 125 minutes de retard sur la fin prévue.
        jdbc.sql("UPDATE reservations SET start_at = now() - interval '3 days 125 minutes',"
                        + " end_at = now() - interval '125 minutes' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        return reservation;
    }

    private ResultActions checkOut(
            String token, String reservation, Integer mileage, Integer fuel, long damages, String settlement)
            throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart(
                        "/api/v1/owner/reservations/" + reservation + "/check-out")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("damagesAmount", String.valueOf(damages))
                .param("damages", "Pare-chocs fendu");
        if (mileage != null) {
            request.param("mileage", String.valueOf(mileage));
        }
        if (fuel != null) {
            request.param("fuelLevel", String.valueOf(fuel));
        }
        if (settlement != null) {
            request.param("settlement", settlement);
        }
        return mvc.perform(request);
    }

    private ResultActions full(String reservation, String settlement) throws Exception {
        return checkOut(token(OWNER), reservation, 45_950, 3, 40_000, settlement);
    }

    private int rate(String reservation) {
        return jdbc.sql("SELECT commission_rate_bp FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(Integer.class)
                .single();
    }

    private String depositStatus(String reservation) {
        return jdbc.sql("SELECT deposit_status FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(String.class)
                .single();
    }

    private long deposit(String reservation, String column) {
        return jdbc.sql("SELECT " + column + " FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .query(Long.class)
                .single();
    }

    // ----- RG-17 : retenus sur la caution -----

    @Test
    void rg17_feesWithheldFromTheDepositOweACommissionExceptForDamages() throws Exception {
        String reservation = running(100_000, true);
        full(reservation, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.lateFee").value(9_375))
                .andExpect(jsonPath("$.fees.kmFee").value(15_000))
                .andExpect(jsonPath("$.fees.fuelFee").value(6_000))
                .andExpect(jsonPath("$.fees.damagesFee").value(40_000))
                .andExpect(jsonPath("$.fees.total").value(TOTAL))
                .andExpect(jsonPath("$.fees.settlement").value("CAUTION"))
                .andExpect(jsonPath("$.fees.withheld").value(TOTAL))
                .andExpect(jsonPath("$.inspection.type").value("RETOUR"));

        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
        assertThat(depositStatus(reservation)).isEqualTo("RETENUE_PARTIELLE");
        assertThat(deposit(reservation, "deposit_withheld")).isEqualTo(TOTAL);
        long commission = COMMISSIONABLE * rate(reservation) / 10_000;
        assertThat(count("SELECT count(*) FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isEqualTo(1);
        assertThat(count("SELECT amount FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isEqualTo(commission);
        // Les dégâts n'entrent pas dans la base : 30 375 et non 70 375.
        assertThat(count("SELECT base_amount FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isEqualTo(COMMISSIONABLE);
        assertThat(jdbc.sql("SELECT direction FROM commissions WHERE transaction_type = 'FRAIS'")
                        .query(String.class)
                        .single())
                .isEqualTo("DUE_PAR_PROPRIETAIRE");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'DEPOSIT_WITHHELD'"))
                .isEqualTo(1);
    }

    @Test
    void rg17_whatIsWithheldNeverExceedsTheDeposit() throws Exception {
        String reservation = running(50_000, true);
        full(reservation, "CAUTION")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.withheld").value(50_000))
                .andExpect(jsonPath("$.fees.total").value(TOTAL));
        assertThat(deposit(reservation, "deposit_withheld")).isEqualTo(50_000);
        assertThat(depositStatus(reservation)).isEqualTo("RETENUE_PARTIELLE");
        // Le surplus (20 375) se règle en espèces : la commission porte toujours sur les frais déclarés.
        assertThat(count("SELECT base_amount FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isEqualTo(COMMISSIONABLE);
    }

    @Test
    void rg17_feesPaidInCashOweACommissionAndTheDepositIsReturnedInFull() throws Exception {
        String reservation = running(100_000, true);
        full(reservation, "ESPECES")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.settlement").value("ESPECES"))
                .andExpect(jsonPath("$.fees.withheld").value(0));
        assertThat(depositStatus(reservation)).isEqualTo("RENDUE");
        assertThat(count("SELECT amount FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isEqualTo(COMMISSIONABLE * rate(reservation) / 10_000);
        assertThat(jdbc.sql("SELECT direction FROM commissions WHERE transaction_type = 'FRAIS'")
                        .query(String.class)
                        .single())
                .isEqualTo("DUE_PAR_PROPRIETAIRE");
    }

    // ----- RG-17 : payés en ligne -----

    @Test
    void rg17_feesPaidOnlineKeepTheCommissionOnThatPaymentAndPayTheRest() throws Exception {
        String reservation = running(100_000, true);
        full(reservation, "EN_LIGNE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.status").value("A_PAYER"));
        // Caution rendue en entier : les frais ne sont pas retenus dessus.
        assertThat(depositStatus(reservation)).isEqualTo("RENDUE");
        assertThat(count("SELECT count(*) FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isZero();

        String fee = jdbc.sql("SELECT id FROM return_fees").query(String.class).single();
        String body = mvc.perform(post("/api/v1/me/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .header("Idempotency-Key", "frais-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                Map.of("reservationId", fee, "transactionType", "FRAIS", "channel", "WAVE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(TOTAL))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String reference = json.readTree(body).get("reference").asString();
        // Un autre client ne paie pas ces frais.
        mvc.perform(post("/api/v1/me/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER))
                        .header("Idempotency-Key", "frais-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                Map.of("reservationId", fee, "transactionType", "FRAIS", "channel", "WAVE"))))
                .andExpect(status().isNotFound());

        webhook(gateway.succeed(providerRef(reference)));

        long commission = COMMISSIONABLE * rate(reservation) / 10_000;
        assertThat(jdbc.sql("SELECT status FROM return_fees")
                        .query(String.class)
                        .single())
                .isEqualTo("REGLE");
        assertThat(count("SELECT amount FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isEqualTo(commission);
        assertThat(jdbc.sql("SELECT direction FROM commissions WHERE transaction_type = 'FRAIS'")
                        .query(String.class)
                        .single())
                .isEqualTo("RETENUE");
        assertThat(count("SELECT base_amount FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isEqualTo(COMMISSIONABLE);
        assertThat(count("SELECT sum(amount) FROM payouts WHERE transaction_type = 'FRAIS'"))
                .isEqualTo(TOTAL - commission);
        // Déjà payés : rien de plus à payer.
        mvc.perform(post("/api/v1/me/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .header("Idempotency-Key", "frais-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                Map.of("reservationId", fee, "transactionType", "FRAIS", "channel", "WAVE"))))
                .andExpect(status().isConflict());
    }

    // ----- cas particuliers -----

    @Test
    void fuel_withoutAPricePerEighthThereIsNoFuelFee() throws Exception {
        String reservation = running(100_000, true);
        jdbc.sql("UPDATE reservations SET fuel_eighth_price = NULL WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        full(reservation, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.fuelFee").value(0))
                .andExpect(jsonPath("$.fees.total").value(TOTAL - 6_000));
    }

    @Test
    void rg17_damagesAloneNeverOweACommission() throws Exception {
        String reservation = running(100_000, true);
        jdbc.sql(
                        "UPDATE reservations SET start_at = now() - interval '3 days', end_at = now() + interval '1 hour' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        checkOut(token(OWNER), reservation, 45_300, 6, 40_000, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.total").value(40_000))
                .andExpect(jsonPath("$.fees.withheld").value(40_000));
        assertThat(count("SELECT count(*) FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isZero();
    }

    @Test
    void rg17_aReturnWithoutFeesChangesNothingForTheDeposit() throws Exception {
        String reservation = running(100_000, true);
        jdbc.sql(
                        "UPDATE reservations SET start_at = now() - interval '3 days', end_at = now() + interval '1 hour' WHERE id = CAST(:id AS uuid)")
                .param("id", reservation)
                .update();
        checkOut(token(OWNER), reservation, 45_300, 6, 0, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.settlement").value("AUCUN"))
                .andExpect(jsonPath("$.fees.total").value(0));
        assertThat(depositStatus(reservation)).isEqualTo("RENDUE");
        assertThat(count("SELECT count(*) FROM commissions WHERE transaction_type = 'FRAIS'"))
                .isZero();
        assertThat(statusOf(reservation)).isEqualTo("TERMINEE");
    }

    @Test
    void fPro33_theFiguresAreRequiredAndCoherent() throws Exception {
        String reservation = running(0, false);
        checkOut(token(OWNER), reservation, null, 3, 0, null)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSPECTION_INVALID_FIGURES"));
        checkOut(token(OWNER), reservation, 45_000, 3, 0, null).andExpect(status().isBadRequest()); // sous le départ
        checkOut(token(OWNER), reservation, 45_300, 9, 0, null).andExpect(status().isBadRequest());
        checkOut(token(OWNER), reservation, 45_300, 3, -5, null).andExpect(status().isBadRequest());
        assertThat(statusOf(reservation)).isEqualTo("EN_COURS");
    }

    @Test
    void rg17_nothingCanBeWithheldFromADepositThatWasNotReceived() throws Exception {
        String reservation = running(100_000, false);
        full(reservation, "CAUTION")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEPOSIT_NOT_RECEIVED"));
        assertThat(statusOf(reservation)).isEqualTo("EN_COURS");
        // Sans caution reçue, le règlement par défaut est en espèces.
        full(reservation, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fees.settlement").value("ESPECES"));
    }

    @Test
    void sec_onlyTheEstablishmentOfTheRentalChecksOutOnce() throws Exception {
        String reservation = running(0, false);
        checkOut(token(OTHER_OWNER), reservation, 45_950, 3, 0, null).andExpect(status().isNotFound());
        checkOut(token(CLIENT), reservation, 45_950, 3, 0, null).andExpect(status().isForbidden());
        full(reservation, null).andExpect(status().isOk());
        full(reservation, null).andExpect(status().isConflict());
    }

    @Test
    void fPro33_thePreviewShowsTheFeesWithoutRecordingAnything() throws Exception {
        String reservation = running(100_000, true);
        mvc.perform(get("/api/v1/owner/reservations/" + reservation + "/check-out/preview")
                        .param("mileage", "45950")
                        .param("fuelLevel", "3")
                        .param("damagesAmount", "40000")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(TOTAL))
                .andExpect(jsonPath("$.extraKm").value(150))
                .andExpect(jsonPath("$.fuelGap").value(3));
        assertThat(statusOf(reservation)).isEqualTo("EN_COURS");
        assertThat(count("SELECT count(*) FROM return_fees")).isZero();
    }

    @Test
    void f_theClientAndTheEstablishmentSeeTheFees() throws Exception {
        String reservation = running(100_000, true);
        full(reservation, null).andExpect(status().isOk());
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/return-fees")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].total").value(TOTAL));
        mvc.perform(get("/api/v1/owner/reservations/" + reservation + "/return-fees")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].damagesFee").value(40_000));
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/return-fees")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        // Le constat de retour est lisible comme celui du départ.
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/inspections")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void fPro33_thePhotosOfTheReturnAreOptionalAndPrivate() throws Exception {
        String reservation = running(0, false);
        MockMultipartHttpServletRequestBuilder request = multipart(
                        "/api/v1/owner/reservations/" + reservation + "/check-out")
                .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                .param("mileage", "45300")
                .param("fuelLevel", "6");
        for (int i = 0; i < 2; i++) {
            request.file(new MockMultipartFile("photos", "r" + i + ".jpg", "image/jpeg", TestImages.jpeg(100, 80)));
        }
        mvc.perform(request).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT count(*) FROM inspection_photos p JOIN inspections i ON i.id = p.inspection_id"
                                + " WHERE i.type = 'RETOUR' AND p.file_id LIKE 'parkimarket/etats-des-lieux/%'")
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
    }
}
