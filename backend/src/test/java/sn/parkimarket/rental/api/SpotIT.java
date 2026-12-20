package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

/** F-PRO-50 à 52 : zones, places, tarifs et plan d'occupation d'un établissement. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SpotIT extends MoneyIT {

    private ResultActions createSpot(String token, String body) throws Exception {
        return mvc.perform(post("/api/v1/owner/parkings/" + parking + "/spots")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String spot(String number, String extra) {
        return "{\"number\":\"" + number + "\",\"type\":\"COUVERTE\",\"size\":\"VOITURE\"" + extra + "}";
    }

    private String spotId(String number) {
        return jdbc.sql("SELECT id FROM parking_spots WHERE number = :n")
                .param("n", number)
                .query(String.class)
                .single();
    }

    @Test
    void fPro50_aSpotNeedsOnlyNumberTypeSizeAndOnePriceAndGoesToThePrincipaleZone() throws Exception {
        createSpot(token(OWNER), spot("A1", ",\"pricePerHour\":500"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.number").value("A1"))
                .andExpect(jsonPath("$.pricePerHour").value(500))
                .andExpect(jsonPath("$.status").value("DISPONIBLE"));
        assertThat(jdbc.sql("SELECT z.name FROM parking_zones z JOIN parking_spots s ON s.zone_id = z.id")
                        .query(String.class)
                        .single())
                .isEqualTo("Principale");
        // Une deuxième place sans zone réutilise la zone « Principale ».
        createSpot(token(OWNER), spot("A2", ",\"pricePerMonth\":30000")).andExpect(status().isCreated());
        assertThat(count("SELECT count(*) FROM parking_zones")).isEqualTo(1);
    }

    @Test
    void fPro51_atLeastOnePriceIsRequiredAndPricesArePositive() throws Exception {
        createSpot(token(OWNER), spot("A1", ""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PRICE_REQUIRED"));
        createSpot(token(OWNER), spot("A1", ",\"pricePerDay\":0")).andExpect(status().isBadRequest());
        assertThat(count("SELECT count(*) FROM parking_spots")).isZero();
    }

    @Test
    void fPro50_aNumberIsUniquePerParkingButFreeAgainAfterDeletion() throws Exception {
        createSpot(token(OWNER), spot("A1", ",\"pricePerDay\":2000")).andExpect(status().isCreated());
        createSpot(token(OWNER), spot("A1", ",\"pricePerDay\":2000"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SPOT_NUMBER_TAKEN"));
        mvc.perform(delete("/api/v1/owner/spots/" + spotId("A1")).header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isNoContent());
        createSpot(token(OWNER), spot("A1", ",\"pricePerDay\":2000")).andExpect(status().isCreated());
    }

    @Test
    void fPro50_zonesAreNamedAndCannotBeDeletedWhileTheyHoldSpots() throws Exception {
        String zone = json.readTree(mvc.perform(post("/api/v1/owner/parkings/" + parking + "/zones")
                                .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Sous-sol\"}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .get("id")
                .asString();
        mvc.perform(post("/api/v1/owner/parkings/" + parking + "/zones")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Sous-sol\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ZONE_NAME_TAKEN"));
        mvc.perform(post("/api/v1/owner/zones/" + zone + "/spots")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(spot("B1", ",\"pricePerHour\":300")))
                .andExpect(status().isCreated());
        mvc.perform(delete("/api/v1/owner/zones/" + zone).header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ZONE_NOT_EMPTY"));
        mvc.perform(delete("/api/v1/owner/spots/" + spotId("B1")).header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isNoContent());
        mvc.perform(delete("/api/v1/owner/zones/" + zone).header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isNoContent());
    }

    @Test
    void fPro52_theOccupancyPlanShowsFreeAndOutOfServiceSpots() throws Exception {
        createSpot(token(OWNER), spot("A1", ",\"pricePerHour\":500")).andExpect(status().isCreated());
        createSpot(token(OWNER), spot("A2", ",\"pricePerHour\":500")).andExpect(status().isCreated());
        mvc.perform(put("/api/v1/owner/spots/" + spotId("A2") + "/status")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"HORS_SERVICE\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/occupancy")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].number").value("A1"))
                .andExpect(jsonPath("$[0].state").value("LIBRE"))
                .andExpect(jsonPath("$[0].zoneName").value("Principale"))
                .andExpect(jsonPath("$[1].state").value("HORS_SERVICE"));
    }

    @Test
    void sec03_onlyTheStaffOfTheParkingReachesItsSpots() throws Exception {
        createSpot(token(OWNER), spot("A1", ",\"pricePerHour\":500")).andExpect(status().isCreated());
        String id = spotId("A1");
        // Un autre propriétaire : « introuvable », jamais un indice.
        createSpot(token(OTHER_OWNER), spot("Z9", ",\"pricePerHour\":500")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/occupancy")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/v1/owner/spots/" + id).header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        // Un client n'a pas la route.
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/spots")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/spots")).andExpect(status().isUnauthorized());
    }
}
