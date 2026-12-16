package sn.parkimarket.rental.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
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

/** F-CLI-22, F-CLI-23, F-CLI-27, F-PRO-30 : récapitulatif avant de réserver, et listes de réservations. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReservationListIT extends MoneyIT {

    private ResultActions quote(String token) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("listingId", listing);
        body.put("start", DAY.atTime(8, 0).toString());
        body.put("end", DAY.plusDays(3).atTime(8, 0).toString());
        body.put("withChauffeur", false);
        return mvc.perform(post("/api/v1/me/reservations/quote")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    @Test
    void f_cli22_theSummaryGivesTheExactPriceAndOnlyTheModesOpenToTheClient() throws Exception {
        quote(token(CLIENT))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(3))
                .andExpect(jsonPath("$.totalAmount").value(75_000))
                .andExpect(jsonPath("$.modes.length()").value(2))
                .andExpect(
                        jsonPath("$.modes[?(@.mode=='EN_LIGNE')].onlineAmount").value(75_000))
                .andExpect(
                        jsonPath("$.modes[?(@.mode=='ESPECES')].onlineAmount").value(0))
                .andExpect(jsonPath("$.modes[?(@.mode=='MIXTE')]").isEmpty());
        // Rien n'est enregistré.
        org.assertj.core.api.Assertions.assertThat(count("SELECT count(*) FROM reservations"))
                .isZero();
    }

    @Test
    void f_cli23_withARequiredDepositTheMixedModeReplacesCash() throws Exception {
        policy("SOUPLE", null, 20);
        quote(token(CLIENT))
                .andExpect(jsonPath("$.modes[?(@.mode=='ESPECES')]").isEmpty())
                .andExpect(jsonPath("$.modes[?(@.mode=='MIXTE')].onlineAmount").value(15_000))
                .andExpect(
                        jsonPath("$.modes[?(@.mode=='MIXTE')].depositPercent").value(20));
        mvc.perform(post("/api/v1/me/reservations/quote")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void f_cli27_aClientListsOnlyHisOwnReservations() throws Exception {
        reserve("EN_LIGNE", 0);
        mvc.perform(get("/api/v1/me/reservations").header(HttpHeaders.AUTHORIZATION, token(CLIENT)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("EN_ATTENTE_PAIEMENT"))
                .andExpect(jsonPath("$[0].listingTitle").isNotEmpty())
                .andExpect(jsonPath("$[0].totalAmount").value(75_000));
        mvc.perform(get("/api/v1/me/reservations").header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void f_pro30_anOwnerListsTheReservationsOfHisEstablishmentOnly() throws Exception {
        reserve("EN_LIGNE", 0);
        String parking = jdbc.sql("SELECT id FROM parkings").query(String.class).single();
        String url = "/api/v1/owner/parkings/" + parking + "/reservations";
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].clientName").isNotEmpty());
        mvc.perform(get(url + "?status=CONFIRMEE").header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, token(CLIENT))).andExpect(status().isForbidden());
    }
}
