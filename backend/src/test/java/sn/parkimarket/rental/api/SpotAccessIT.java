package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;

/** F-CLI-43, F-PRO-36, F-PRO-52, F-PRO-53 : QR code d'une place, entrées, sorties, dépassement et plan d'occupation. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SpotAccessIT extends MoneyIT {

    String spot;

    @BeforeEach
    void aSpot() throws Exception {
        verifyIdentity();
        spot = json.readTree(mvc.perform(
                                post("/api/v1/owner/parkings/" + parking + "/spots")
                                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                "{\"number\":\"A1\",\"type\":\"COUVERTE\",\"size\":\"VOITURE\",\"pricePerHour\":500}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
    }

    /** Une réservation en espèces de 2 h qui commence maintenant (confirmée d'office). */
    private String bookNow() throws Exception {
        return book(LocalDateTime.now(sn.parkimarket.common.time.BusinessTime.ZONE));
    }

    private String book(LocalDateTime start) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("spotId", spot);
        body.put("unit", "HEURE");
        body.put("quantity", 2);
        body.put("start", start.toString());
        body.put("plateNumber", "dk-777-zz");
        body.put("paymentMode", "ESPECES");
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

    private ResultActions entry(String token, String id) throws Exception {
        return mvc.perform(
                post("/api/v1/owner/spot-bookings/" + id + "/entry").header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions exit(String token, String id) throws Exception {
        return mvc.perform(
                post("/api/v1/owner/spot-bookings/" + id + "/exit").header(HttpHeaders.AUTHORIZATION, token));
    }

    private String qr(String id) throws Exception {
        mvc.perform(get("/api/v1/me/spot-bookings/" + id + "/qr").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.IMAGE_PNG));
        return jdbc.sql("SELECT qr_token FROM spot_bookings WHERE id = :id")
                .param("id", UUID.fromString(id))
                .query(String.class)
                .single();
    }

    private ResultActions scan(String token, String code) throws Exception {
        return mvc.perform(post("/api/v1/owner/parkings/" + parking + "/spot-bookings/scan")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("code", code))));
    }

    private String statusOfBooking(String id) {
        return jdbc.sql("SELECT status FROM spot_bookings WHERE id = :id")
                .param("id", UUID.fromString(id))
                .query(String.class)
                .single();
    }

    private ResultActions occupancy() throws Exception {
        return mvc.perform(get("/api/v1/owner/parkings/" + parking + "/occupancy")
                .header(HttpHeaders.AUTHORIZATION, token(OWNER)));
    }

    @Test
    void fCli43_theQrCodeCarriesAnOpaqueTokenAndOnlyTheOwnerOfTheBookingGetsIt() throws Exception {
        String id = bookNow();
        String token = qr(id);
        assertThat(token).hasSizeGreaterThanOrEqualTo(32).doesNotContain(id);
        assertThat(qr(id)).isEqualTo(token); // stable
        mvc.perform(get("/api/v1/me/spot-bookings/" + id + "/qr").header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
    }

    @Test
    void fPro36_aScanByTheStaffGivesTheBookingAndAnUnknownOrForeignCodeIsNotFound() throws Exception {
        String id = bookNow();
        String code = "PKP-" + qr(id);
        scan(token(OWNER), code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.action").value("ENTRY"))
                .andExpect(jsonPath("$.booking.plateNumber").value("DK-777-ZZ"));
        scan(token(OWNER), "PKP-inconnu").andExpect(status().isNotFound());
        scan(token(OTHER_OWNER), code).andExpect(status().isNotFound());
        scan(token(CLIENT), code).andExpect(status().isForbidden());
    }

    @Test
    void fPro53_theVehicleEntersAndLeavesOnTimeWithoutAnyCharge() throws Exception {
        String id = bookNow();
        entry(token(OWNER), id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_COURS"));
        entry(token(OWNER), id).andExpect(status().isConflict());
        occupancy().andExpect(jsonPath("$[0].state").value("OCCUPEE"));

        exit(token(OWNER), id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TERMINEE"))
                .andExpect(jsonPath("$.overstayHours").value(0));
        exit(token(OWNER), id).andExpect(status().isConflict());
        assertThat(count("SELECT count(*) FROM payments WHERE transaction_type = 'FRAIS'"))
                .isZero();
        occupancy().andExpect(jsonPath("$[0].state").value("LIBRE"));
    }

    @Test
    void fPro53_theVehicleCannotEnterBeforeTheStartAndOnlyTheStaffOfThePlaceDoesIt() throws Exception {
        String later = book(
                LocalDateTime.now(sn.parkimarket.common.time.BusinessTime.ZONE).plusDays(2));
        entry(token(OWNER), later)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("OUTSIDE_PERIOD"));
        String id = bookNow();
        entry(token(OTHER_OWNER), id).andExpect(status().isNotFound());
        entry(token(CLIENT), id).andExpect(status().isForbidden());
        assertThat(statusOfBooking(id)).isEqualTo("CONFIRMEE");
    }

    @Test
    void fPro53_everyStartedHourOverTheEndIsBilledAtTheHourlyTariffPaidOnSiteWithTheCommissionDue() throws Exception {
        String id = bookNow();
        entry(token(OWNER), id).andExpect(status().isOk());
        // Le véhicule est resté 61 minutes de trop : 2 heures entamées × 500 FCFA.
        jdbc.sql("UPDATE spot_bookings SET start_at = now() - interval '181 minutes',"
                        + " end_at = now() - interval '61 minutes'")
                .update();
        // Encore dedans après la fin : la place reste occupée.
        occupancy().andExpect(jsonPath("$[0].state").value("OCCUPEE"));

        exit(token(OWNER), id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overstayHours").value(2))
                .andExpect(jsonPath("$.overstayAmount").value(1_000));
        assertThat(jdbc.sql("SELECT status || ' ' || received_amount FROM payments WHERE transaction_type = 'FRAIS'")
                        .query(String.class)
                        .single())
                .isEqualTo("ENCAISSE 1000");
        // Commission « place » de 10 % sur le dépassement, due par l'établissement.
        assertThat(jdbc.sql("SELECT transaction_type || ' ' || direction || ' ' || amount FROM commissions"
                                + " WHERE base_amount = 1000")
                        .query(String.class)
                        .single())
                .isEqualTo("PLACE DUE_PAR_PROPRIETAIRE 100");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'SPOT_OVERSTAY'"))
                .isEqualTo(1);
    }

    @Test
    void fPro53_theVehicleIsFoundByItsPlateInAnyCaseAndOnlyInTheStaffsParking() throws Exception {
        String id = bookNow();
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/spot-bookings/by-plate")
                        .param("plate", "Dk-777-zz")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].action").value("ENTRY"))
                .andExpect(jsonPath("$[0].booking.id").value(id));
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/spot-bookings/by-plate")
                        .param("plate", "DK-777-ZZ")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/spot-bookings/by-plate")
                        .param("plate", "AUTRE")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void fPro52_theOccupancyPlanShowsReservedOccupiedFreeAndOutOfService() throws Exception {
        occupancy().andExpect(jsonPath("$[0].state").value("LIBRE"));
        String id = bookNow();
        occupancy().andExpect(jsonPath("$[0].state").value("RESERVEE"));
        entry(token(OWNER), id).andExpect(status().isOk());
        occupancy().andExpect(jsonPath("$[0].state").value("OCCUPEE"));
        exit(token(OWNER), id).andExpect(status().isOk());
        jdbc.sql("UPDATE parking_spots SET status = 'HORS_SERVICE'").update();
        occupancy().andExpect(jsonPath("$[0].state").value("HORS_SERVICE"));
    }
}
