package sn.parkimarket.vehicle.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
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

/** F-PRO-10, F-PRO-11, F-PRO-12, F-PRO-14, RG-03, F-ADM-02, SEC-03, SEC-06. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class VehicleIT {

    private static final String OWNER = "+221771111111";
    private static final String OTHER = "+221772222222";
    private static final String ADMIN = "+221773333333";
    private static final String PASSWORD = "Dakar2026";
    private static final byte[] PDF = "%PDF-1.7 essai".getBytes(StandardCharsets.US_ASCII);
    private static final String VEHICLES = "/api/v1/owner/vehicles/";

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
    private String otherParking;

    @BeforeEach
    void twoEstablishments() throws Exception {
        clear();
        account(OWNER, "OWNER");
        account(OTHER, "OWNER");
        account(ADMIN, "ADMIN");
        owner = signIn(OWNER);
        other = signIn(OTHER);
        admin = signIn(ADMIN);
        parking = establishment(OWNER, "Parc Fann");
        otherParking = establishment(OTHER, "Parc Mermoz");
    }

    @AfterEach
    void clear() {
        for (String table : new String[] {"notifications", "vehicles", "parkings", "audit_logs", "users"}) {
            jdbc.sql("DELETE FROM " + table).update();
        }
        jdbc.sql("DELETE FROM models WHERE name IN ('Niva')").update();
        jdbc.sql("DELETE FROM brands WHERE name = 'Lada'").update();
    }

    @Test
    void fPro10_categoryAndSeatsComeFromTheModel() throws Exception {
        create(owner, parking, vehicle("dk 1234 ab"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.brandName").value("Toyota"))
                .andExpect(jsonPath("$.modelName").value("Hiace"))
                .andExpect(jsonPath("$.seats").value(15))
                .andExpect(jsonPath("$.categoryId").isNotEmpty())
                .andExpect(jsonPath("$.plateNumber").value("DK1234AB"))
                .andExpect(jsonPath("$.status").value("DISPONIBLE"))
                .andExpect(jsonPath("$.documentsVerified").value(false));
        mvc.perform(get("/api/v1/owner/parkings/" + parking + "/vehicles").header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void rg03_aPlateIsUniqueUntilTheVehicleIsSoldOrDeleted() throws Exception {
        String first = id(create(owner, parking, vehicle("DK-1234-AB")));
        create(other, otherParking, vehicle("dk 1234 ab"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PLATE_TAKEN"));

        // RG-32 : « vendu » ne se règle plus à la main ; la vente le fait (ici simulée en base).
        setStatus(owner, first, "VENDU").andExpect(status().isConflict());
        jdbc.sql("UPDATE vehicles SET status = 'VENDU' WHERE id = CAST(:id AS uuid)")
                .param("id", first)
                .update();
        String second = id(create(other, otherParking, vehicle("DK1234AB")).andExpect(status().isCreated()));
        setStatus(owner, first, "DISPONIBLE").andExpect(jsonPath("$.code").value("PLATE_TAKEN"));

        mvc.perform(delete(VEHICLES + second).header(HttpHeaders.AUTHORIZATION, other))
                .andExpect(status().isNoContent());
        setStatus(owner, first, "DISPONIBLE").andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT count(*) FROM vehicles").query(Long.class).single())
                .isEqualTo(2);
    }

    @Test
    void rg03_withoutAPlateTheChassisNumberIsRequiredAndUnique() throws Exception {
        Map<String, Object> unregistered = vehicle(null);
        unregistered.put("unregistered", true);
        create(owner, parking, unregistered).andExpect(status().isBadRequest());

        unregistered.put("vin", "jtf-123 456");
        create(owner, parking, unregistered)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vin").value("JTF123456"));
        create(other, otherParking, unregistered)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VIN_TAKEN"));
    }

    @Test
    void sec03_anotherOwnerCannotReachTheVehicle() throws Exception {
        String id = id(create(owner, parking, vehicle("DK1")));
        String document = document(id, "CARTE_GRISE", null);
        String content = VEHICLES + id + "/documents/" + document + "/content";

        create(other, parking, vehicle("DK2")).andExpect(status().isNotFound());
        for (MockHttpServletRequestBuilder request : List.of(
                get(VEHICLES + id),
                get(content),
                delete(VEHICLES + id),
                get("/api/v1/owner/parkings/" + parking + "/vehicles"))) {
            mvc.perform(request.header(HttpHeaders.AUTHORIZATION, other)).andExpect(status().isNotFound());
        }
        photo(other, id).andExpect(status().isNotFound());
        setStatus(other, id, "VENDU").andExpect(status().isNotFound());
        send(put(VEHICLES + id), other, vehicle("DK3")).andExpect(status().isNotFound());
        mvc.perform(get(content)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/vehicles/" + id).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isForbidden());
    }

    @Test
    void sectionF_aSuspendedEstablishmentIsReadOnly() throws Exception {
        String id = id(create(owner, parking, vehicle("DK1")));
        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU' WHERE name = 'Parc Fann'")
                .update();

        mvc.perform(get(VEHICLES + id).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isOk());
        send(put(VEHICLES + id), owner, vehicle("DK1"))
                .andExpect(jsonPath("$.code").value("ESTABLISHMENT_LOCKED"));
        create(owner, parking, vehicle("DK2")).andExpect(status().isConflict());
    }

    @Test
    void fPro11_photosAreLimitedAndTheFirstIsTheMainOne() throws Exception {
        String id = id(create(owner, parking, vehicle("DK1")));
        photo(owner, id).andExpect(status().isOk());
        JsonNode two = body(photo(owner, id));
        String first = two.get("photos").get(0).get("id").asString();
        String second = two.get("photos").get(1).get("id").asString();

        send(put(VEHICLES + id + "/photos/order"), owner, Map.of("photoIds", List.of(second, first)))
                .andExpect(jsonPath("$.photos[0].id").value(second));
        send(put(VEHICLES + id + "/photos/order"), owner, Map.of("photoIds", List.of(second)))
                .andExpect(status().isBadRequest());
        mvc.perform(delete(VEHICLES + id + "/photos/" + second).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isNoContent());

        for (int count = 1; count < 15; count++) {
            photo(owner, id).andExpect(status().isOk());
        }
        photo(owner, id).andExpect(jsonPath("$.code").value("LIMIT_REACHED"));
        mvc.perform(multipart(VEHICLES + id + "/photos")
                        .file(new MockMultipartFile("file", "a.pdf", "image/png", PDF))
                        .header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void fPro12_theBadgeAppearsOnceTheThreeDocumentsAreApproved() throws Exception {
        String id = id(create(owner, parking, vehicle("DK1")));
        mvc.perform(multipart(VEHICLES + id + "/documents")
                        .file(new MockMultipartFile("file", "a.pdf", "application/pdf", PDF))
                        .param("type", "ASSURANCE")
                        .header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isBadRequest());
        String card = document(id, "CARTE_GRISE", null);
        String insurance = document(id, "ASSURANCE", "2099-01-01");
        String inspection = document(id, "VISITE_TECHNIQUE", "2099-01-01");
        mvc.perform(get("/api/v1/admin/vehicles/inbox").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.pendingDocumentCount").value(1));

        mvc.perform(get("/api/v1/admin/vehicles/" + id + "/documents/" + card + "/content")
                        .header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs WHERE action = 'DOCUMENT_VIEWED'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        approve(id, card).andExpect(jsonPath("$.documentsVerified").value(false));
        approve(id, insurance);
        approve(id, inspection).andExpect(jsonPath("$.documentsVerified").value(true));
        approve(id, card).andExpect(status().isConflict());

        // Un nouveau dépôt remplace la pièce et retire le badge jusqu'au contrôle.
        document(id, "ASSURANCE", "2099-06-01");
        mvc.perform(get(VEHICLES + id).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.documents.length()").value(3))
                .andExpect(jsonPath("$.documentsVerified").value(false));
    }

    @Test
    void section132_aRefusedDocumentIsReportedToTheOwnerWithItsReason() throws Exception {
        String id = id(create(owner, parking, vehicle("DK1")));
        String card = document(id, "CARTE_GRISE", null);

        send(
                        post("/api/v1/admin/vehicles/" + id + "/documents/" + card + "/reject"),
                        admin,
                        Map.of("reason", "Photo illisible"))
                .andExpect(status().isOk());

        assertThat(jdbc.sql("SELECT type || ' ' || channels || ' ' || body FROM notifications")
                        .query(String.class)
                        .single())
                .startsWith("VEHICLE_DOCUMENT_REJECTED APP,SMS")
                .contains("Carte grise", "DK1", "Motif : Photo illisible");
    }

    @Test
    void fAdm02_aTypedModelIsAddedToTheReferentialByAnAdministrator() throws Exception {
        Map<String, Object> typed = vehicle("DK1");
        typed.remove("modelId");
        typed.put("brandName", "Lada");
        typed.put("modelName", "Niva");
        String id = id(create(owner, parking, typed).andExpect(status().isCreated()));
        typed.put("plateNumber", "DK2");
        String twin = id(create(owner, parking, typed));
        mvc.perform(get("/api/v1/admin/vehicles/inbox").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.missingModelCount").value(2));
        String suv = jdbc.sql("SELECT CAST(id AS text) FROM categories WHERE name = 'SUV'")
                .query(String.class)
                .single();

        send(
                        post("/api/v1/admin/vehicles/" + id + "/new-model"),
                        admin,
                        Map.of("brandName", "Lada", "modelName", "Niva", "categoryId", suv, "seats", 4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.modelName").value("Niva"))
                .andExpect(jsonPath("$.seats").value(4));

        mvc.perform(get(VEHICLES + twin).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.modelId").isNotEmpty());
    }

    @Test
    void fAdm02_aTypedModelCanBeAttachedToAnExistingOne() throws Exception {
        Map<String, Object> typed = vehicle("DK1");
        typed.remove("modelId");
        typed.put("brandName", "Toyota");
        typed.put("modelName", "Hiace L2");
        String id = id(create(owner, parking, typed));

        send(post("/api/v1/admin/vehicles/" + id + "/model"), admin, Map.of("modelId", hiace()))
                .andExpect(jsonPath("$.modelName").value("Hiace"));
        send(post("/api/v1/admin/vehicles/" + id + "/model"), admin, Map.of("modelId", hiace()))
                .andExpect(status().isConflict());
    }

    private String hiace() {
        return jdbc.sql("SELECT CAST(id AS text) FROM models WHERE name = 'Hiace'")
                .query(String.class)
                .single();
    }

    private Map<String, Object> vehicle(String plate) {
        Map<String, Object> body = new HashMap<>();
        body.put("modelId", hiace());
        body.put("plateNumber", plate);
        body.put("unregistered", false);
        return body;
    }

    private String establishment(String phone, String name) {
        return jdbc.sql("""
                        INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)
                        SELECT u.id, 'PARKING', :name, :name, '+221338000000', c.id, 'VALIDE'
                        FROM users u, cities c WHERE u.phone = :phone AND c.name = 'Dakar'
                        RETURNING CAST(id AS text)
                        """)
                .param("name", name)
                .param("phone", phone)
                .query(String.class)
                .single();
    }

    private ResultActions create(String token, String parkingId, Map<String, Object> body) throws Exception {
        return send(post("/api/v1/owner/parkings/" + parkingId + "/vehicles"), token, body);
    }

    private ResultActions setStatus(String token, String id, String next) throws Exception {
        return send(put(VEHICLES + id + "/status"), token, Map.of("status", next));
    }

    private ResultActions photo(String token, String id) throws Exception {
        return mvc.perform(multipart(VEHICLES + id + "/photos")
                .file(new MockMultipartFile("file", "photo.png", "image/png", TestImages.png(40, 30)))
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private String document(String id, String type, String expiresAt) throws Exception {
        var request = multipart(VEHICLES + id + "/documents")
                .file(new MockMultipartFile("file", "piece.pdf", "application/pdf", PDF))
                .param("type", type)
                .header(HttpHeaders.AUTHORIZATION, owner);
        if (expiresAt != null) {
            request.param("expiresAt", expiresAt);
        }
        for (JsonNode document :
                body(mvc.perform(request).andExpect(status().isOk())).get("documents")) {
            if (type.equals(document.get("type").asString())) {
                return document.get("id").asString();
            }
        }
        throw new AssertionError(type);
    }

    private ResultActions approve(String id, String documentId) throws Exception {
        return mvc.perform(post("/api/v1/admin/vehicles/" + id + "/documents/" + documentId + "/approve")
                .header(HttpHeaders.AUTHORIZATION, admin));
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
