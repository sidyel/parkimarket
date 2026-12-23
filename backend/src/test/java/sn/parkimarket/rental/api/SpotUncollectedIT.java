package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.MutableClock;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.spot.application.SpotCashFollowUp;
import sn.parkimarket.spot.application.SpotLifecycleService;

/**
 * 6.0, 8.5 : une place terminée sans encaissement confirmé sous 24 h apparaît dans les alertes de l'administrateur,
 * pour le paiement direct et le mode mixte, que le véhicule soit entré ou non.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SpotUncollectedIT extends MoneyIT {

    @TestConfiguration(proxyBeanMethods = false)
    static class TimeConfiguration {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.now());
        }
    }

    @Autowired
    private MutableClock clock;

    @Autowired
    private SpotCashFollowUp followUp;

    @Autowired
    private SpotLifecycleService lifecycle;

    String spot;

    @BeforeEach
    void aSpot() throws Exception {
        clock.advance(Duration.between(clock.instant(), Instant.now()));
        verifyIdentity();
        spot = json.readTree(mvc.perform(
                                post("/api/v1/owner/parkings/" + parking + "/spots")
                                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"number\":\"A1\",\"type\":\"COUVERTE\",\"size\":\"VOITURE\",\"pricePerHour\":500,\"pricePerDay\":4000,\"pricePerMonth\":60000}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
    }

    /** Une journée qui commence maintenant. */
    private String bookNow(String mode) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("spotId", spot);
        body.put("unit", "JOUR");
        body.put("quantity", 1);
        body.put(
                "start",
                LocalDateTime.ofInstant(clock.instant(), BusinessTime.ZONE).toString());
        body.put("plateNumber", "dk-555-aa");
        body.put("paymentMode", mode);
        return json.readTree(mvc.perform(post("/api/v1/me/spot-bookings")
                                .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(body)))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
    }

    private void payDeposit(String bookingId) throws Exception {
        String reference = json.readTree(mvc.perform(post("/api/v1/me/payments/initiate")
                                .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                                .header("Idempotency-Key", "cle-" + UUID.randomUUID())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(json.writeValueAsString(Map.of(
                                        "reservationId", bookingId, "channel", "WAVE", "transactionType", "PLACE"))))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("reference")
                .asString();
        webhook(gateway.succeed(providerRef(reference)));
    }

    private ResultActions staff(String id, String action) throws Exception {
        return mvc.perform(post("/api/v1/owner/spot-bookings/" + id + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, token(OWNER)));
    }

    private ResultActions collect(String id, long amount) throws Exception {
        return mvc.perform(post("/api/v1/owner/spot-bookings/" + id + "/cash-received")
                .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":" + amount + "}"));
    }

    private long alerts() {
        return count("SELECT count(*) FROM admin_alerts WHERE type = 'SPOT_NOT_COLLECTED' AND resolved_at IS NULL");
    }

    @Test
    void s8_5_aDirectPlaceWhoseVehicleCameAndLeftWithoutAnyCollectionIsReportedAfter24Hours() throws Exception {
        String booking = bookNow("ESPECES");
        staff(booking, "entry").andExpect(status().isOk());
        staff(booking, "exit").andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM spot_bookings WHERE uncollected_alert_at IS NOT NULL"))
                .isEqualTo(1);
        // Avant 24 h, rien.
        clock.advance(Duration.ofHours(23));
        assertThat(followUp.alertUncollected()).isZero();
        clock.advance(Duration.ofHours(2));
        assertThat(followUp.alertUncollected()).isEqualTo(1);
        assertThat(alerts()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT entity_type || ' ' || detail FROM admin_alerts")
                        .query(String.class)
                        .single())
                .startsWith("SPOT_BOOKING Place ")
                .endsWith("terminée sans encaissement confirmé");
        // Une seule fois.
        assertThat(followUp.alertUncollected()).isZero();
        assertThat(alerts()).isEqualTo(1);
    }

    @Test
    void s8_5_aDirectPlaceWhosePeriodEndedWithoutAnyEntryIsReportedToo() throws Exception {
        String booking = bookNow("ESPECES");
        // La période (un jour) est finie sans entrée : la réservation se termine, puis 24 h plus tard l'alerte.
        clock.advance(Duration.ofHours(25));
        assertThat(lifecycle.completeEnded()).isEqualTo(1);
        assertThat(bookingStatus(booking)).isEqualTo("TERMINEE");
        clock.advance(Duration.ofHours(25));
        assertThat(followUp.alertUncollected()).isEqualTo(1);
        assertThat(alerts()).isEqualTo(1);
    }

    @Test
    void s8_5_aMixedPlaceWithItsBalanceNeverCollectedIsReportedButACollectedOneIsNot() throws Exception {
        policy(null, true, 30);
        String uncollected = bookNow("MIXTE");
        payDeposit(uncollected);
        staff(uncollected, "entry").andExpect(status().isOk());
        staff(uncollected, "exit").andExpect(status().isOk());

        // Une seconde place, dont le solde est bien encaissé.
        String other = json.readTree(mvc.perform(
                                post("/api/v1/owner/parkings/" + parking + "/spots")
                                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"number\":\"A2\",\"type\":\"COUVERTE\",\"size\":\"VOITURE\",\"pricePerHour\":500,\"pricePerDay\":4000,\"pricePerMonth\":60000}"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
        spot = other;
        String collected = bookNow("MIXTE");
        payDeposit(collected);
        staff(collected, "entry").andExpect(status().isOk());
        collect(collected, 2_800).andExpect(status().isOk());
        staff(collected, "exit").andExpect(status().isOk());

        clock.advance(Duration.ofHours(25));
        assertThat(followUp.alertUncollected()).isEqualTo(1);
        assertThat(jdbc.sql("SELECT entity_id FROM admin_alerts WHERE type = 'SPOT_NOT_COLLECTED'")
                        .query(UUID.class)
                        .single())
                .isEqualTo(UUID.fromString(uncollected));
    }

    @Test
    void s8_5_anOnlinePlaceNeverRaisesTheAlert() throws Exception {
        String booking = bookNow("EN_LIGNE");
        payDeposit(booking);
        staff(booking, "entry").andExpect(status().isOk());
        staff(booking, "exit").andExpect(status().isOk());
        clock.advance(Duration.ofHours(25));
        assertThat(followUp.alertUncollected()).isZero();
        assertThat(alerts()).isZero();
    }

    private String bookingStatus(String id) {
        return jdbc.sql("SELECT status FROM spot_bookings WHERE id = CAST(:id AS uuid)")
                .param("id", id)
                .query(String.class)
                .single();
    }
}
