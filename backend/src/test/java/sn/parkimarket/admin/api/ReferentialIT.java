package sn.parkimarket.admin.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-ADM-23 : référentiels, données initiales et journal d'audit. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ReferentialIT {

    private static final String ADMIN = "+221771111111";
    private static final String CLIENT = "+221772222222";
    private static final String PASSWORD = "Dakar2026";
    private static final String PREFIX = "Essai";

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

    private String adminToken;

    @BeforeEach
    void admin() throws Exception {
        jdbc.sql("DELETE FROM audit_logs").update();
        jdbc.sql("DELETE FROM users").update();
        account(ADMIN, "ADMIN");
        account(CLIENT, "CLIENT");
        adminToken = token(ADMIN);
    }

    /** Les données initiales restent intactes pour les autres tests. */
    @AfterEach
    void removeTestRows() {
        for (String table : List.of("models", "districts", "brands", "cities", "categories", "equipment")) {
            jdbc.sql("DELETE FROM " + table + " WHERE name LIKE 'Essai%'").update();
        }
    }

    @Test
    void fAdm23_seedsTheSenegaleseReferentials() throws Exception {
        JsonNode categories = list("categories", null);
        assertThat(categories.valueStream().map(item -> item.get("name").asString()))
                .containsExactly("Citadine", "Berline", "SUV", "4x4", "Pick-up", "Utilitaire", "Minibus", "Luxe");
        assertThat(list("cities", null)
                        .valueStream()
                        .map(item -> item.get("slug").asString()))
                .contains("dakar", "thies", "saint-louis", "ziguinchor");
        assertThat(list("cities", null).size()).isGreaterThanOrEqualTo(45);
        assertThat(list("brands", null).size()).isGreaterThanOrEqualTo(15);
        assertThat(list("equipments", null).size()).isGreaterThanOrEqualTo(10);

        JsonNode dakar = find(list("cities", null), "Dakar");
        JsonNode districts = list("districts", dakar.get("id").asString());
        assertThat(districts.valueStream().map(item -> item.get("slug").asString()))
                .contains("almadies", "liberte-6", "sacre-coeur");
        assertThat(districts.valueStream().map(item -> item.get("parentId").asString()))
                .containsOnly(dakar.get("id").asString());

        JsonNode toyota = find(list("brands", null), "Toyota");
        assertThat(find(list("models", toyota.get("id").asString()), "Land Cruiser Prado")
                        .get("categoryId")
                        .asString())
                .isEqualTo(find(categories, "4x4").get("id").asString());
    }

    @Test
    void fAdm23_appliesTheCorrectionsOfTheProofreading() throws Exception {
        JsonNode categories = list("categories", null);
        String toyota = find(list("brands", null), "Toyota").get("id").asString();
        JsonNode models = list("models", toyota);
        assertThat(find(models, "Corolla").get("categoryId").asString())
                .isEqualTo(find(categories, "Berline").get("id").asString());
        for (String name : List.of("Hilux", "Land Cruiser Pick-up")) {
            assertThat(find(models, name).get("categoryId").asString())
                    .isEqualTo(find(categories, "Pick-up").get("id").asString());
        }
        String dacia = find(list("brands", null), "Dacia").get("id").asString();
        assertThat(list("models", dacia)
                        .valueStream()
                        .map(item -> item.get("name").asString()))
                .contains("Duster")
                .doesNotContain("Duster Stepway");
        assertThat(list("equipments", null)
                        .valueStream()
                        .map(item -> item.get("name").asString()))
                .doesNotContain("Climatisation", "Siège enfant");

        JsonNode cities = list("cities", null);
        assertThat(cities.valueStream().map(item -> item.get("slug").asString()))
                .contains("diass", "joal-fadiouth", "ourossogui");
        assertThat(districtSlugs(cities, "Diass")).containsExactly("aeroport-aibd");
        assertThat(districtSlugs(cities, "Keur Massar")).contains("yeumbeul", "malika");
        assertThat(districtSlugs(cities, "Pikine")).contains("dalifort").doesNotContain("yeumbeul");
        // Le slug d'un quartier n'est unique que dans sa ville.
        for (String city : List.of("Thiès", "Mbour", "Ziguinchor")) {
            assertThat(districtSlugs(cities, city)).contains("escale");
        }
    }

    private List<String> districtSlugs(JsonNode cities, String city) throws Exception {
        return list("districts", find(cities, city).get("id").asString())
                .valueStream()
                .map(item -> item.get("slug").asString())
                .toList();
    }

    @Test
    void fAdm23_addsRenamesAndRemovesAnItemKeepingItsAddress() throws Exception {
        String id = id(create("cities", Map.of("name", "  Essai   Ville ", "region", "Dakar"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Essai Ville"))
                .andExpect(jsonPath("$.slug").value("essai-ville")));

        update("cities", id, Map.of("name", "Essai Cité", "region", "Thiès"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Essai Cité"))
                .andExpect(jsonPath("$.region").value("Thiès"))
                .andExpect(jsonPath("$.slug").value("essai-ville"));

        remove("cities", id).andExpect(status().isNoContent());
        assertThat(list("cities", null)
                        .valueStream()
                        .map(item -> item.get("name").asString()))
                .doesNotContain("Essai Cité");
        // Suppression logique : la ligne reste (RG-05), et le nom redevient libre.
        assertThat(jdbc.sql("SELECT count(*) FROM cities WHERE deleted_at IS NOT NULL AND name = 'Essai Cité'")
                        .query(Long.class)
                        .single())
                .isEqualTo(1);
        create("cities", Map.of("name", "Essai Ville", "region", "Dakar")).andExpect(status().isCreated());
        remove("cities", id).andExpect(status().isNotFound());
    }

    @Test
    void fAdm23_refusesDuplicatesAndItemsStillInUse() throws Exception {
        create("brands", Map.of("name", "toyota"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERENTIAL_DUPLICATE"));
        create("cities", Map.of("name", "Essai Dakar", "region", "Dakar")).andExpect(status().isCreated());
        create("cities", Map.of("name", "Essai-Dakar", "region", "Dakar")).andExpect(status().isConflict());

        String toyota = find(list("brands", null), "Toyota").get("id").asString();
        remove("brands", toyota)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("REFERENTIAL_IN_USE"));
        remove("categories", find(list("categories", null), "SUV").get("id").asString())
                .andExpect(status().isConflict());
        remove("cities", find(list("cities", null), "Dakar").get("id").asString())
                .andExpect(status().isConflict());
    }

    @Test
    void fAdm23_aModelNeedsItsBrandAndCategory() throws Exception {
        String suv = find(list("categories", null), "SUV").get("id").asString();
        String brand = id(create("brands", Map.of("name", "Essai Auto")).andExpect(status().isCreated()));

        create("models", Map.of("name", "Essai M", "categoryId", suv)).andExpect(status().isBadRequest());
        create("models", Map.of("name", "Essai M", "parentId", brand)).andExpect(status().isBadRequest());
        create("models", Map.of("name", "Essai M", "parentId", suv, "categoryId", suv))
                .andExpect(status().isBadRequest());
        create("models", Map.of("name", "Essai M", "parentId", brand, "categoryId", suv))
                .andExpect(status().isCreated());
        create("cities", Map.of("name", "Essai sans région")).andExpect(status().isBadRequest());
        create("brands", Map.of("name", " -- ")).andExpect(status().isBadRequest());
    }

    @Test
    void sec03_onlyAnAdministratorChangesReferentials() throws Exception {
        String body = json.writeValueAsString(Map.of("name", "Essai"));
        mvc.perform(post("/api/v1/admin/referentials/brands")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/admin/referentials/brands")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/public/referentials/unknown")).andExpect(status().isNotFound());
    }

    @Test
    void fAdm53_journalsEveryChange() throws Exception {
        String id = id(create("equipments", Map.of("name", "Essai GPS")));
        update("equipments", id, Map.of("name", "Essai GPS 2"));
        remove("equipments", id);

        assertThat(jdbc.sql("SELECT action FROM audit_logs WHERE entity_id = CAST(:id AS uuid) ORDER BY created_at")
                        .param("id", id)
                        .query(String.class)
                        .list())
                .containsExactly("REFERENTIAL_CREATED", "REFERENTIAL_UPDATED", "REFERENTIAL_DELETED");
        assertThat(jdbc.sql("SELECT CAST(before AS text) FROM audit_logs WHERE action = 'REFERENTIAL_UPDATED'")
                        .query(String.class)
                        .single())
                .contains("Essai GPS");
    }

    private JsonNode list(String type, String parentId) throws Exception {
        var request = get("/api/v1/public/referentials/" + type);
        if (parentId != null) {
            request.param("parentId", parentId);
        }
        return json.readTree(mvc.perform(request)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    }

    private static JsonNode find(JsonNode items, String name) {
        return items.valueStream()
                .filter(item -> item.get("name").asString().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private ResultActions create(String type, Map<String, String> body) throws Exception {
        return mvc.perform(post("/api/v1/admin/referentials/" + type)
                .header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(new HashMap<>(body))));
    }

    private ResultActions update(String type, String id, Map<String, String> body) throws Exception {
        return mvc.perform(put("/api/v1/admin/referentials/" + type + "/" + id)
                .header(HttpHeaders.AUTHORIZATION, adminToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private ResultActions remove(String type, String id) throws Exception {
        return mvc.perform(
                delete("/api/v1/admin/referentials/" + type + "/" + id).header(HttpHeaders.AUTHORIZATION, adminToken));
    }

    private String id(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString())
                .get("id")
                .asString();
    }

    private void account(String phone, String role) {
        users.create(new NewAccount("Awa", "Diop", phone, null, passwordEncoder.encode(PASSWORD), true, false));
        jdbc.sql("UPDATE user_roles SET role = :role WHERE user_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("role", role)
                .param("phone", phone)
                .update();
    }

    private String token(String phone) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", phone, "password", PASSWORD))))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }
}
