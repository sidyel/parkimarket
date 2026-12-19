package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.image.TestImages;
import sn.parkimarket.notification.application.SmsSender;
import tools.jackson.databind.JsonNode;

/** F-PRO-32, F-CLI-28, 10.3 : état des lieux de départ, photos privées, signature du client. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class InspectionIT extends MoneyIT {

    @MockitoBean
    private SmsSender sms;

    private MockMultipartHttpServletRequestBuilder checkIn(String token, String reservation, int photos, int fuel) {
        MockMultipartHttpServletRequestBuilder request = multipart(
                        "/api/v1/owner/reservations/" + reservation + "/check-in")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("mileage", "45200")
                .param("fuelLevel", String.valueOf(fuel))
                .param("notes", "Rayure légère sur l'aile gauche")
                .param("damages", "Rayure aile gauche");
        for (int i = 0; i < photos; i++) {
            request.file(new MockMultipartFile("photos", "p" + i + ".jpg", "image/jpeg", TestImages.jpeg(200, 150)));
        }
        return request;
    }

    private ResultActions checkIn(String reservation, int photos) throws Exception {
        return mvc.perform(checkIn(token(OWNER), reservation, photos, 6));
    }

    private JsonNode inspections(String token, String path) throws Exception {
        return json.readTree(mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    }

    private String ready() throws Exception {
        verifyIdentity();
        return paid(0);
    }

    @Test
    void fPro32_checkInHandsTheVehicleOverAndKeepsTheConstatWithPrivatePhotos() throws Exception {
        String reservation = ready();
        checkIn(reservation, 6)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.type").value("DEPART"))
                .andExpect(jsonPath("$.mileage").value(45200))
                .andExpect(jsonPath("$.fuelLevel").value(6))
                .andExpect(jsonPath("$.damages[0]").value("Rayure aile gauche"))
                .andExpect(jsonPath("$.photos.length()").value(6))
                .andExpect(jsonPath("$.signedAt").doesNotExist())
                .andExpect(jsonPath("$.signable").value(true));

        assertThat(statusOf(reservation)).isEqualTo("EN_COURS");
        // Photos privées, rangées sous l'état des lieux de cette location (parkimarket/etats-des-lieux/{id}/).
        assertThat(jdbc.sql("SELECT count(*) FROM inspection_photos WHERE file_id LIKE :prefix")
                        .param("prefix", "parkimarket/etats-des-lieux/" + reservation + "/%")
                        .query(Long.class)
                        .single())
                .isEqualTo(6);
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'INSPECTION_TO_SIGN'"))
                .isEqualTo(1);
    }

    @Test
    void fPro32_atLeastSixPhotosAreNeededAndNothingChangesWithoutThem() throws Exception {
        String reservation = ready();
        checkIn(reservation, 5)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSPECTION_PHOTOS_MISSING"));
        mvc.perform(checkIn(token(OWNER), reservation, 6, 9))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSPECTION_INVALID_FIGURES"));

        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
        assertThat(count("SELECT count(*) FROM inspections")).isZero();
    }

    @Test
    void fPro32_theOldHandoverRouteIsClosedAndNothingChanges() throws Exception {
        String reservation = ready();
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/handover")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSPECTION_REQUIRED"));
        action(token(OTHER_OWNER), "/api/v1/owner/reservations/" + reservation + "/handover")
                .andExpect(status().isNotFound());
        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
    }

    @Test
    void fPro32_theRulesOfTheHandoverStillApply() throws Exception {
        String reservation = paid(0); // identité du client non validée (RG-14)
        checkIn(reservation, 6)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDENTITY_NOT_VERIFIED"));
        assertThat(count("SELECT count(*) FROM inspections")).isZero();

        verifyIdentity();
        checkIn(reservation, 6).andExpect(status().isOk());
        // Pas deux fois.
        checkIn(reservation, 6).andExpect(status().isConflict());
        assertThat(count("SELECT count(*) FROM inspections")).isEqualTo(1);
    }

    @Test
    void sec_onlyTheEstablishmentAndTheClientOfTheRentalCanSeeTheConstat() throws Exception {
        String reservation = ready();
        checkIn(reservation, 6).andExpect(status().isOk());
        mvc.perform(checkIn(token(OTHER_OWNER), reservation, 6, 6)).andExpect(status().isNotFound());

        assertThat(inspections(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/inspections"))
                .hasSize(1);
        JsonNode mine = inspections(token(CLIENT), "/api/v1/me/reservations/" + reservation + "/inspections");
        assertThat(mine).hasSize(1);
        assertThat(mine.get(0).get("photos")).hasSize(6);
        mvc.perform(get("/api/v1/me/reservations/" + reservation + "/inspections")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/owner/reservations/" + reservation + "/inspections")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());
    }

    private String smsCode() {
        ArgumentCaptor<String> message = ArgumentCaptor.forClass(String.class);
        verify(sms, atLeastOnce()).send(eq(CLIENT), message.capture());
        Matcher found = null;
        for (String text : message.getAllValues()) {
            Matcher matcher = Pattern.compile("votre code est (\\d+)").matcher(text);
            if (matcher.find()) {
                found = matcher;
            }
        }
        assertThat(found).isNotNull();
        return found.group(1);
    }

    private ResultActions sign(boolean accepted, String code) throws Exception {
        return mvc.perform(post("/api/v1/me/reservations/" + currentReservation + "/sign-inspection")
                .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("type", "DEPART", "accepted", accepted, "code", code))));
    }

    private String currentReservation;

    private void askForCode() throws Exception {
        mvc.perform(post("/api/v1/me/reservations/" + currentReservation + "/sign-inspection/code")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("type", "DEPART"))))
                .andExpect(status().isNoContent());
    }

    @Test
    void fCli28_theClientSignsWithTheBoxAndTheCodeReceivedBySms() throws Exception {
        currentReservation = ready();
        checkIn(currentReservation, 6).andExpect(status().isOk());

        askForCode();
        String code = smsCode();
        sign(false, code)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSPECTION_SIGNATURE_NOT_ACCEPTED"));
        sign(true, "000000".equals(code) ? "111111" : "000000").andExpect(status().isBadRequest());
        sign(true, code)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].signedAt").exists())
                .andExpect(jsonPath("$[0].signable").value(false));
        // Une seule signature.
        askForCodeRefused();
    }

    private void askForCodeRefused() throws Exception {
        mvc.perform(post("/api/v1/me/reservations/" + currentReservation + "/sign-inspection/code")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("type", "DEPART"))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSPECTION_NOT_SIGNABLE"));
    }

    @Test
    void fCli28_theSignatureIsNotRequiredAndCanComeLaterOnlyWithinTheDelay() throws Exception {
        currentReservation = ready();
        checkIn(currentReservation, 6).andExpect(status().isOk());
        // Sans signature, la location suit son cours : rendre le véhicule reste possible.
        action(token(OWNER), "/api/v1/owner/reservations/" + currentReservation + "/return")
                .andExpect(status().isOk());

        jdbc.sql("UPDATE inspections SET sign_until = now() - interval '1 minute'")
                .update();
        askForCodeRefused();
        JsonNode view = inspections(token(CLIENT), "/api/v1/me/reservations/" + currentReservation + "/inspections");
        assertThat(view.get(0).get("signable").asBoolean()).isFalse();
        assertThat(view.get(0).get("signedAt").isNull()
                        || view.get(0).path("signedAt").isMissingNode())
                .isTrue();
    }

    private ResultActions clientPhotos(String token, int count) throws Exception {
        var request = multipart("/api/v1/me/reservations/" + currentReservation + "/inspections/DEPART/client-photos")
                .header(HttpHeaders.AUTHORIZATION, token);
        for (int i = 0; i < count; i++) {
            request.file(new MockMultipartFile("photos", "c" + i + ".jpg", "image/jpeg", TestImages.jpeg(120, 90)));
        }
        return mvc.perform(request);
    }

    @Test
    void fCli28_theClientCanSignWithADisagreementAndOwnPhotosSeenByTheEstablishment() throws Exception {
        currentReservation = ready();
        checkIn(currentReservation, 6).andExpect(status().isOk());
        clientPhotos(token(CLIENT), 2)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].clientPhotos.length()").value(2))
                .andExpect(jsonPath("$[0].photos.length()").value(6));
        clientPhotos(token(CLIENT), 9).andExpect(status().isBadRequest()); // plafond de 10 au total
        clientPhotos(token(OTHER_OWNER), 1).andExpect(status().isNotFound());

        askForCode();
        mvc.perform(post("/api/v1/me/reservations/" + currentReservation + "/sign-inspection")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of(
                                "type",
                                "DEPART",
                                "accepted",
                                true,
                                "code",
                                smsCode(),
                                "comment",
                                "La rayure sur le pare-chocs n'est pas notée"))))
                .andExpect(status().isOk());

        JsonNode seen = inspections(token(OWNER), "/api/v1/owner/reservations/" + currentReservation + "/inspections");
        assertThat(seen.get(0).get("clientComment").asText()).contains("pare-chocs");
        assertThat(seen.get(0).get("clientPhotos")).hasSize(2);
        assertThat(
                        count(
                                "SELECT count(*) FROM inspection_photos WHERE author = 'CLIENT' AND file_id LIKE 'parkimarket/etats-des-lieux/%'"))
                .isEqualTo(2);
        // Signé : plus d'ajout.
        clientPhotos(token(CLIENT), 1).andExpect(status().isConflict());
    }

    @Test
    void sec_aStrangerCannotAskForTheCodeOrSign() throws Exception {
        currentReservation = ready();
        checkIn(currentReservation, 6).andExpect(status().isOk());
        mvc.perform(post("/api/v1/me/reservations/" + currentReservation + "/sign-inspection/code")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("type", "DEPART"))))
                .andExpect(status().isNotFound());
    }
}
