package sn.parkimarket.parking.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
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
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.image.TestImages;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-PRO-01, F-PRO-03, F-PRO-12, SEC-03, SEC-06. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class EstablishmentIT {

    private static final String OWNER = "+221771111111";
    private static final String OTHER = "+221772222222";
    private static final String ADMIN = "+221773333333";
    private static final String PASSWORD = "Dakar2026";
    private static final byte[] PDF = "%PDF-1.7 essai".getBytes(StandardCharsets.US_ASCII);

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

    @BeforeEach
    void accounts() throws Exception {
        clear();
        account(OWNER, "CLIENT");
        account(OTHER, "CLIENT");
        account(ADMIN, "ADMIN");
        owner = signIn(OWNER);
        other = signIn(OTHER);
        admin = signIn(ADMIN);
    }

    /** La base est partagée avec les autres tests, qui suppriment les comptes. */
    @AfterEach
    void clear() {
        for (String table :
                new String[] {"notifications", "parking_documents", "parking_photos", "parkings", "audit_logs", "users"
                }) {
            jdbc.sql("DELETE FROM " + table).update();
        }
    }

    @Test
    void fPro01_aRequestWaitsForValidationAndListsWhatIsMissing() throws Exception {
        create(owner, request("Parking Liberté 6"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("EN_ATTENTE_VALIDATION"))
                .andExpect(jsonPath("$.slug").value("parking-liberte-6"))
                .andExpect(jsonPath("$.phone").value("+221338000000"))
                .andExpect(jsonPath("$.missingDocuments.length()").value(1));
        // F-PRO-03 : plusieurs établissements, adresses distinctes même à nom égal.
        create(owner, request("Parking Liberté 6")).andExpect(jsonPath("$.slug").value("parking-liberte-6-2"));
        mvc.perform(get("/api/v1/me/establishments").header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.length()").value(2));
    }

    /** Règle de simplicité : type, nom et ville suffisent ; le numéro du compte sert par défaut. */
    @Test
    void fPro01_typeNameAndCityAreEnough() throws Exception {
        Map<String, Object> body = Map.of("type", "PARKING", "name", "Parc simple", "cityId", id("cities", "Dakar"));
        create(owner, body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.phone").value(OWNER))
                .andExpect(jsonPath("$.address").doesNotExist());
    }

    @Test
    void fPro01_refusesAWrongNumberPlaceOrType() throws Exception {
        Map<String, Object> body = request("Essai");
        body.put("phone", "33 800 00 00");
        create(owner, body).andExpect(status().isBadRequest());
        body = request("Essai");
        body.put("districtId", id("districts", "Almadies"));
        body.put("cityId", id("cities", "Thiès"));
        create(owner, body).andExpect(status().isBadRequest());
        body = request("Essai");
        body.put("type", "VENDEUR_INTERNATIONAL");
        create(owner, body).andExpect(status().isBadRequest());
        body = request("Essai");
        body.remove("name");
        create(owner, body).andExpect(status().isBadRequest());
    }

    @Test
    void sec06_documentsArePrivateAndEveryReadIsJournaled() throws Exception {
        String id = created(owner);
        JsonNode dossier = body(document(owner, id, "NINEA", PDF).andExpect(status().isOk()));
        assertThat(dossier.toString()).doesNotContain("parkimarket/documents", "res.cloudinary.com");
        String path = "/" + id + "/documents/" + firstDocument(dossier) + "/content";

        mvc.perform(get("/api/v1/me/establishments" + path).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(content().bytes(PDF))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
        mvc.perform(get("/api/v1/admin/parkings" + path).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk());
        // SEC-03 : ni un autre compte, ni un visiteur.
        mvc.perform(get("/api/v1/me/establishments" + path).header(HttpHeaders.AUTHORIZATION, other))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/parkings" + path).header(HttpHeaders.AUTHORIZATION, other))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/me/establishments" + path)).andExpect(status().isUnauthorized());

        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs WHERE action = 'DOCUMENT_VIEWED'")
                        .query(Long.class)
                        .single())
                .isEqualTo(2);
    }

    @Test
    void sec06_judgesDocumentsOnTheirContentAndStripsImageMetadata() throws Exception {
        String id = created(owner);
        document(owner, id, "RCCM", "<html></html>".getBytes(StandardCharsets.US_ASCII))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_DOCUMENT"));

        JsonNode dossier = body(document(owner, id, "CNI_GERANT", TestImages.jpegWithExif(60, 30, 1, "GPS-14.69")));
        byte[] stored = mvc.perform(
                        get("/api/v1/me/establishments/" + id + "/documents/" + firstDocument(dossier) + "/content")
                                .header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(content().contentType(MediaType.IMAGE_JPEG))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain("GPS-", "Exif");
    }

    @Test
    void fPro01_aNewDocumentReplacesTheOneOfTheSameType() throws Exception {
        String id = created(owner);
        document(owner, id, "NINEA", PDF);
        document(owner, id, "NINEA", PDF)
                .andExpect(jsonPath("$.documents.length()").value(1));
        document(owner, id, "RCCM", PDF);
        document(owner, id, "CNI_GERANT", PDF)
                .andExpect(jsonPath("$.missingDocuments.length()").value(0));
        // RG-05 : la pièce remplacée reste.
        assertThat(jdbc.sql("SELECT count(*) FROM parking_documents")
                        .query(Long.class)
                        .single())
                .isEqualTo(4);

        jdbc.sql("UPDATE parkings SET status = 'VALIDE'").update();
        document(owner, id, "CNI_GERANT", PDF)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ESTABLISHMENT_LOCKED"));
    }

    @Test
    void ux21_photosArePublicInThreeSizes() throws Exception {
        String id = created(owner);
        JsonNode dossier = body(photo(owner, id, TestImages.png(40, 30)).andExpect(status().isOk()));
        JsonNode added = dossier.get("photos").get(0);
        String src = added.get("image").get("src").asString();
        assertThat(src).doesNotContain("sig=");
        mvc.perform(get(URI.create(src))).andExpect(status().isOk());

        String path =
                "/api/v1/me/establishments/" + id + "/photos/" + added.get("id").asString();
        photo(other, id, TestImages.png(4, 4)).andExpect(status().isNotFound());
        mvc.perform(delete(path).header(HttpHeaders.AUTHORIZATION, other)).andExpect(status().isNotFound());
        mvc.perform(delete(path).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isNoContent());
    }

    @Test
    void sec04_limitsPendingRequestsFromTheSettings() throws Exception {
        for (int index = 0; index < 5; index++) {
            create(owner, request("Parc " + index)).andExpect(status().isCreated());
        }
        create(owner, request("Parc de trop"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LIMIT_REACHED"));
    }

    private String id(String table, String name) {
        return jdbc.sql("SELECT CAST(id AS text) FROM " + table + " WHERE name = :name")
                .param("name", name)
                .query(String.class)
                .single();
    }

    private Map<String, Object> request(String name) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", "PARKING");
        body.put("name", name);
        body.put("ninea", "001234567");
        body.put("rccm", "SN-DKR-2026-A-1");
        body.put("phone", "+221 33 800 00 00");
        body.put("address", "Rue 10");
        body.put("cityId", id("cities", "Dakar"));
        return body;
    }

    private ResultActions create(String token, Map<String, Object> body) throws Exception {
        return mvc.perform(post("/api/v1/me/establishments")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private String created(String token) throws Exception {
        return body(create(token, request("Parc d'essai"))).get("id").asString();
    }

    private static String firstDocument(JsonNode dossier) {
        return dossier.get("documents").get(0).get("id").asString();
    }

    private ResultActions document(String token, String id, String type, byte[] content) throws Exception {
        return mvc.perform(multipart("/api/v1/me/establishments/" + id + "/documents")
                .file(new MockMultipartFile("file", "../piece.pdf", "application/pdf", content))
                .param("type", type)
                .header(HttpHeaders.AUTHORIZATION, token));
    }

    private ResultActions photo(String token, String id, byte[] content) throws Exception {
        return mvc.perform(multipart("/api/v1/me/establishments/" + id + "/photos")
                .file(new MockMultipartFile("file", "photo.png", "image/png", content))
                .header(HttpHeaders.AUTHORIZATION, token));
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
