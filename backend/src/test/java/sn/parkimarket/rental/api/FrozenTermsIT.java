package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;

/**
 * Ce que le client a accepté en réservant ne change plus ensuite, quoi que modifient l'établissement ou
 * l'administrateur (8.2, RG-14, F-PRO-05). Chaque test réserve, change la source, puis va au bout de l'effet.
 * Le barème d'annulation est couvert par {@link CancellationIT}.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class FrozenTermsIT extends MoneyIT {

    private void policyWith(Map<String, Object> values) throws Exception {
        mvc.perform(put("/api/v1/owner/parkings/" + parking + "/rental-policy")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(values)))
                .andExpect(status().isOk());
    }

    private ResultActions view(String id) throws Exception {
        return mvc.perform(get("/api/v1/me/reservations/" + id).header(HttpHeaders.AUTHORIZATION, token(CLIENT)));
    }

    private void payOnline(String id) throws Exception {
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), id, "cle-fige-" + id))));
    }

    private long onlinePaymentAmount() {
        return count("SELECT amount FROM payments WHERE mode = 'EN_LIGNE'");
    }

    private void serviceFeeRate(int basisPoints) throws Exception {
        mvc.perform(post("/api/v1/admin/commission-rates")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"transactionType\":\"SERVICE_FEE\",\"rateBp\":" + basisPoints + "}"))
                .andExpect(status().isCreated());
    }

    @Test
    void r8_1_theDepositAskedInMixedModeIsTheOneOfTheBooking() throws Exception {
        policy(null, null, 20);
        String reservation = reserve("MIXTE", 0);
        policy(null, null, 50);

        payOnline(reservation);

        assertThat(onlinePaymentAmount()).isEqualTo(15_000);
        assertThat(count("SELECT amount FROM payments WHERE mode = 'ESPECES'")).isEqualTo(60_000);
    }

    @Test
    void r8_2_thePriceIsTheOneOfTheBooking() throws Exception {
        String reservation = reserve("EN_LIGNE", 0);
        jdbc.sql("UPDATE rental_terms SET price_per_day = 99000").update();

        payOnline(reservation);

        assertThat(onlinePaymentAmount()).isEqualTo(75_000);
        view(reservation).andExpect(jsonPath("$.totalAmount").value(75_000));
    }

    @Test
    void fCli21_theOptionsAreTheOnesOfTheBooking() throws Exception {
        jdbc.sql("INSERT INTO listing_options (listing_id, position, name, price, pricing_unit)"
                        + " VALUES (:listing, 0, 'Siège bébé', 5000, 'PAR_JOUR')")
                .param("listing", listing)
                .update();
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("listingId", listing);
        body.put("start", DAY.atTime(8, 0).toString());
        body.put("end", DAY.plusDays(3).atTime(8, 0).toString());
        body.put("withChauffeur", false);
        body.put("paymentMode", "EN_LIGNE");
        body.put("optionPositions", List.of(0));
        String created = mvc.perform(post("/api/v1/me/reservations")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String reservation = json.readTree(created).get("id").asString();
        jdbc.sql("UPDATE listing_options SET name = 'Siège enfant', price = 40000")
                .update();

        payOnline(reservation);

        assertThat(onlinePaymentAmount()).isEqualTo(90_000);
        assertThat(jdbc.sql("SELECT name FROM reservation_options")
                        .query(String.class)
                        .single())
                .isEqualTo("Siège bébé");
        assertThat(count("SELECT amount FROM reservation_options")).isEqualTo(15_000);
    }

    @Test
    void r8_2_theServiceFeeIsTheOneOfTheBooking() throws Exception {
        serviceFeeRate(1_000);
        try {
            String reservation = reserve("EN_LIGNE", 0);
            serviceFeeRate(5_000);

            payOnline(reservation);

            assertThat(count("SELECT service_fee FROM reservations")).isEqualTo(7_500);
            assertThat(onlinePaymentAmount()).isEqualTo(82_500);
        } finally {
            serviceFeeRate(0);
        }
    }

    @Test
    void rg14_raisingTheMinimumAgeDoesNotTouchAnAcceptedReservation() throws Exception {
        String reservation = reserve("EN_LIGNE", 0);
        policyWith(Map.of("minDriverAge", 99));

        payOnline(reservation);
        verifyIdentity();

        checkIn(token(OWNER), reservation)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("DEPART"));
        assertThat(statusOf(reservation)).isEqualTo("EN_COURS");
        // La nouvelle condition vaut bien pour la réservation suivante.
        book(token(CLIENT), "EN_LIGNE", 10).andExpect(jsonPath("$.code").value("DRIVER_TOO_YOUNG"));
    }

    @Test
    void rg14_raisingTheLicenseSeniorityDoesNotTouchAnAcceptedReservation() throws Exception {
        String reservation = reserve("EN_LIGNE", 0);
        policyWith(Map.of("minLicenseYears", 60));

        payOnline(reservation);
        verifyIdentity();

        checkIn(token(OWNER), reservation)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("DEPART"));
        assertThat(statusOf(reservation)).isEqualTo("EN_COURS");
        book(token(CLIENT), "EN_LIGNE", 10).andExpect(jsonPath("$.code").value("LICENSE_TOO_RECENT"));
    }

    @Test
    void fPro05_bookedWithAutomaticConfirmationStaysAutomatic() throws Exception {
        policy(null, true, null);
        String reservation = reserve("EN_LIGNE", 0);
        policy(null, false, null);

        payOnline(reservation);

        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
    }

    @Test
    void fPro05_bookedWithManualConfirmationStaysManual() throws Exception {
        policy(null, false, null);
        String reservation = reserve("EN_LIGNE", 0);
        policy(null, true, null);

        payOnline(reservation);

        assertThat(statusOf(reservation)).isEqualTo("EN_ATTENTE_CONFIRMATION");
    }

    @Test
    void fPro05_theDefaultConfirmationSettingIsFrozenToo() throws Exception {
        String reservation = reserve("EN_LIGNE", 0);
        jdbc.sql("UPDATE settings SET value = 'false' WHERE key = 'rental.default_auto_confirm'")
                .update();
        try {
            payOnline(reservation);
            assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
        } finally {
            jdbc.sql("UPDATE settings SET value = 'true' WHERE key = 'rental.default_auto_confirm'")
                    .update();
        }
    }

    @Test
    void fPro05_aLatePaymentReinstatesWithTheModeOfTheBooking() throws Exception {
        policy(null, false, null);
        String reservation = reserve("EN_LIGNE", 0);
        String reference = pay(token(CLIENT), reservation, "cle-fige-tardif");
        jdbc.sql("UPDATE reservations SET status = 'EXPIREE', payment_expires_at = now() - make_interval(secs => :s)")
                .param("s", Duration.ofMinutes(5).toSeconds())
                .update();
        policy(null, true, null);

        webhook(gateway.succeed(providerRef(reference)));

        assertThat(statusOf(reservation)).isEqualTo("EN_ATTENTE_CONFIRMATION");
    }
}
