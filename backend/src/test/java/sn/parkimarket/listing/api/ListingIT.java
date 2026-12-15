package sn.parkimarket.listing.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.image.TestImages;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-PRO-20, F-PRO-21, F-PRO-24, F-ADM-20, RG-04, SEC-03. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ListingIT {

    private static final String OWNER = "+221771111111";
    private static final String OTHER = "+221772222222";
    private static final String ADMIN = "+221773333333";
    private static final String PASSWORD = "Dakar2026";
    private static final String LISTINGS = "/api/v1/owner/listings/";
    private static final String ADMIN_URL = "/api/v1/admin/listings/";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private UserService users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String owner;
    private String other;
    private String admin;
    private String parking;
    private String vehicle;

    @BeforeEach
    void aVehicleWithItsPhotos() throws Exception {
        clear();
        account(OWNER, "OWNER");
        account(OTHER, "OWNER");
        account(ADMIN, "ADMIN");
        owner = signIn(OWNER);
        other = signIn(OTHER);
        admin = signIn(ADMIN);
        parking = jdbc.sql("""
                        INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)
                        SELECT u.id, 'PARKING', 'Parc Fann', 'parc-fann', '+221338000000', c.id, 'VALIDE'
                        FROM users u, cities c WHERE u.phone = :phone AND c.name = 'Dakar'
                        RETURNING CAST(id AS text)
                        """).param("phone", OWNER).query(String.class).single();
        vehicle = id(send(post("/api/v1/owner/parkings/" + parking + "/vehicles"), owner, vehicle("DK1234", 2020)));
        photo().andExpect(status().isOk());
        photo();
        photo();
    }

    @AfterEach
    void clear() {
        for (String table : new String[] {"notifications", "listings", "vehicles", "parkings", "audit_logs", "users"}) {
            jdbc.sql("DELETE FROM " + table).update();
        }
    }

    @Test
    void fPro20_onlyThePriceIsRequiredAndTheTitleIsGenerated() throws Exception {
        rental(Map.of("rental", Map.of())).andExpect(status().isBadRequest());
        rental(price(25000))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("BROUILLON"))
                .andExpect(jsonPath("$.title").value("Toyota Hiace 2020 à Dakar"))
                .andExpect(jsonPath("$.rental.minDays").value(1))
                .andExpect(jsonPath("$.rental.maxDays").value(30))
                .andExpect(jsonPath("$.missing").isEmpty())
                .andExpect(jsonPath("$.path")
                        .value(org.hamcrest.Matchers.startsWith("/vehicule/toyota-hiace-2020-a-dakar-")));
        rental(price(30000)).andExpect(jsonPath("$.code").value("LISTING_DUPLICATE"));
    }

    @Test
    void fPro11_publicationNeedsThePhotosAndTheSearchInformation() throws Exception {
        String bare = id(send(post("/api/v1/owner/parkings/" + parking + "/vehicles"), owner, vehicle("DK9999", null)));
        String listing = id(send(
                post("/api/v1/owner/listings"),
                owner,
                Map.of("vehicleId", bare, "type", "VENTE", "content", Map.of("sale", Map.of("price", 5_000_000)))));

        act(LISTINGS + listing + "/submit", owner)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LISTING_INCOMPLETE"));
        mvc.perform(get(LISTINGS + listing).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.missing[0]").value("PHOTOS"))
                .andExpect(jsonPath("$.missing[1]").value("YEAR"));
    }

    @Test
    void fAdm20_aListingWithoutTheBadgeIsModeratedThenVisible() throws Exception {
        String id = submitted();
        visible(id).andExpect(status().isNotFound());
        mvc.perform(get(ADMIN_URL + "inbox").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.pendingCount").value(1));

        decide(id, "approve", null).andExpect(jsonPath("$.status").value("PUBLIEE"));

        visible(id)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Toyota Hiace 2020 à Dakar"))
                .andExpect(jsonPath("$.plateNumber").doesNotExist());
        assertThat(jdbc.sql("SELECT type FROM notifications")
                        .query(String.class)
                        .single())
                .isEqualTo("LISTING_APPROVED");
    }

    @Test
    void fAdm20_decisionsAreTakenOnTheVersionThatWasRead() throws Exception {
        String id = submitted();
        long version = version(id);
        decide(id, "request-correction", "Ajoutez l'intérieur")
                .andExpect(jsonPath("$.status").value("BROUILLON"));
        send(post(ADMIN_URL + id + "/approve"), admin, Map.of("version", version))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    @Test
    void rg04_aSuspendedEstablishmentOrAccountHidesItsListings() throws Exception {
        String id = published();
        for (String[] change : new String[][] {
            {"UPDATE parkings SET status = 'SUSPENDU'", "UPDATE parkings SET status = 'VALIDE'"},
            {"UPDATE users SET status = 'SUSPENDU' WHERE phone = '" + OWNER + "'", "UPDATE users SET status = 'ACTIF'"},
            {"UPDATE vehicles SET status = 'VENDU'", "UPDATE vehicles SET status = 'DISPONIBLE'"},
        }) {
            jdbc.sql(change[0]).update();
            visible(id).andExpect(status().isNotFound());
            jdbc.sql(change[1]).update();
            visible(id).andExpect(status().isOk());
        }
    }

    @Test
    void fPro24_withoutTheBadgeTheOldVersionStaysUntilTheDecision() throws Exception {
        String id = published();

        send(put(LISTINGS + id), owner, Map.of("title", "Minibus climatisé", "rental", Map.of("pricePerDay", 40000)))
                .andExpect(jsonPath("$.title").value("Toyota Hiace 2020 à Dakar"))
                .andExpect(jsonPath("$.pendingTitle").value("Minibus climatisé"))
                .andExpect(jsonPath("$.rental.pricePerDay").value(40000));
        photo();
        visible(id)
                .andExpect(jsonPath("$.title").value("Toyota Hiace 2020 à Dakar"))
                .andExpect(jsonPath("$.photos.length()").value(3))
                .andExpect(jsonPath("$.rental.pricePerDay").value(40000));

        send(put("/api/v1/owner/vehicles/" + vehicle), owner, vehicle("DK1234", 2024))
                .andExpect(jsonPath("$.code").value("LISTING_LOCKED"));

        decide(id, "approve-change", null).andExpect(jsonPath("$.title").value("Minibus climatisé"));
        visible(id).andExpect(jsonPath("$.photos.length()").value(4));

        act(LISTINGS + id + "/suspend", owner).andExpect(jsonPath("$.status").value("SUSPENDUE"));
        send(put("/api/v1/owner/vehicles/" + vehicle), owner, vehicle("DK1234", 2024))
                .andExpect(status().isOk());
        act(LISTINGS + id + "/submit", owner).andExpect(jsonPath("$.status").value("EN_MODERATION"));
    }

    @Test
    void fPro24_withTheBadgeEverythingIsImmediate() throws Exception {
        jdbc.sql("UPDATE parkings SET verified = true").update();
        String id = id(rental(price(25000)));
        act(LISTINGS + id + "/submit", owner).andExpect(jsonPath("$.status").value("PUBLIEE"));

        send(put("/api/v1/owner/vehicles/" + vehicle), owner, vehicle("DK1234", 2024))
                .andExpect(status().isOk());
        visible(id).andExpect(jsonPath("$.title").value("Toyota Hiace 2024 à Dakar"));
    }

    @Test
    void fPro11_anOnlineListingKeepsItsPhotosAndItsPlate() throws Exception {
        String id = published();
        String photo = body(mvc.perform(
                        get("/api/v1/owner/vehicles/" + vehicle).header(HttpHeaders.AUTHORIZATION, owner)))
                .get("photos")
                .get(0)
                .get("id")
                .asString();

        mvc.perform(delete("/api/v1/owner/vehicles/" + vehicle + "/photos/" + photo)
                        .header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.code").value("LISTING_REQUIRES"));
        Map<String, Object> unregistered = vehicle(null, 2020);
        unregistered.put("unregistered", true);
        unregistered.put("vin", "VF1");
        send(put("/api/v1/owner/vehicles/" + vehicle), owner, unregistered)
                .andExpect(jsonPath("$.code").value("LISTING_REQUIRES"));

        mvc.perform(delete("/api/v1/owner/vehicles/" + vehicle).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isNoContent());
        visible(id).andExpect(status().isNotFound());
    }

    @Test
    void sec03_anotherOwnerCannotReachTheListing() throws Exception {
        String id = id(rental(price(25000)));
        for (MockHttpServletRequestBuilder request : List.of(
                get(LISTINGS + id),
                post(LISTINGS + id + "/submit"),
                delete(LISTINGS + id),
                get("/api/v1/owner/parkings/" + parking + "/listings"),
                get("/api/v1/owner/parkings/" + parking + "/rental-policy"))) {
            mvc.perform(request.header(HttpHeaders.AUTHORIZATION, other)).andExpect(status().isNotFound());
        }
        send(put(LISTINGS + id), other, price(1)).andExpect(status().isNotFound());
        send(
                        post("/api/v1/owner/listings"),
                        other,
                        Map.of("vehicleId", vehicle, "type", "VENTE", "content", Map.of("sale", Map.of("price", 1))))
                .andExpect(status().isNotFound());
        mvc.perform(get(ADMIN_URL + id).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isForbidden());
    }

    @Test
    void rg14_rentalConditionsAreOptionalWithDefaults() throws Exception {
        String url = "/api/v1/owner/parkings/" + parking + "/rental-policy";
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.minDriverAge").value(21))
                .andExpect(jsonPath("$.minLicenseYears").value(2));
        send(put(url), owner, Map.of("minDriverAge", 25, "deposit", 100000))
                .andExpect(jsonPath("$.minDriverAge").value(25))
                .andExpect(jsonPath("$.minLicenseYears").value(2));
    }

    private Map<String, Object> vehicle(String plate, Integer year) {
        Map<String, Object> body = new HashMap<>();
        body.put(
                "modelId",
                jdbc.sql("SELECT CAST(id AS text) FROM models WHERE name = 'Hiace'")
                        .query(String.class)
                        .single());
        body.put("plateNumber", plate);
        body.put("unregistered", false);
        body.put("year", year);
        body.put("fuel", "DIESEL");
        body.put("gearbox", "MANUELLE");
        return body;
    }

    private static Map<String, Object> price(long pricePerDay) {
        return Map.of("rental", Map.of("pricePerDay", pricePerDay));
    }

    private ResultActions rental(Map<String, Object> content) throws Exception {
        return send(
                post("/api/v1/owner/listings"),
                owner,
                Map.of("vehicleId", vehicle, "type", "LOCATION", "content", content));
    }

    private String submitted() throws Exception {
        String id = id(rental(price(25000)));
        act(LISTINGS + id + "/submit", owner).andExpect(jsonPath("$.status").value("EN_MODERATION"));
        return id;
    }

    private String published() throws Exception {
        String id = submitted();
        decide(id, "approve", null).andExpect(status().isOk());
        return id;
    }

    private long version(String id) {
        return jdbc.sql("SELECT version FROM listings WHERE CAST(id AS text) = :id")
                .param("id", id)
                .query(Long.class)
                .single();
    }

    private ResultActions decide(String id, String action, String reason) throws Exception {
        Map<String, Object> body = new HashMap<>();
        body.put("version", version(id));
        body.put("reason", reason);
        return send(post(ADMIN_URL + id + "/" + action), admin, body);
    }

    private ResultActions visible(String id) throws Exception {
        return mvc.perform(get("/api/v1/public/listings/" + id));
    }

    private ResultActions photo() throws Exception {
        return mvc.perform(multipart("/api/v1/owner/vehicles/" + vehicle + "/photos")
                .file(new MockMultipartFile("file", "photo.png", "image/png", TestImages.png(40, 30)))
                .header(HttpHeaders.AUTHORIZATION, owner));
    }

    private ResultActions act(String url, String token) throws Exception {
        return mvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, Map<String, ?> body)
            throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private String id(ResultActions result) throws Exception {
        return body(result).get("id").asString();
    }

    private JsonNode body(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString());
    }

    private void account(String phone, String role) {
        users.create(new NewAccount("Awa", "Diop", phone, null, passwordEncoder.encode(PASSWORD), true, false));
        jdbc.sql("UPDATE user_roles SET role = :role WHERE user_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("role", role)
                .param("phone", phone)
                .update();
    }

    private String signIn(String phone) throws Exception {
        JsonNode session = body(mvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("identifier", phone, "password", PASSWORD)))));
        return "Bearer " + session.get("accessToken").asString();
    }
}
