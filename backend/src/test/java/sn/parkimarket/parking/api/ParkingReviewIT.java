package sn.parkimarket.parking.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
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
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** F-ADM-02, F-ADM-11, F-ADM-13, 9.6, 13.2, SEC-03. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ParkingReviewIT {

    private static final String OWNER = "+221771111111";
    private static final String ADMIN = "+221773333333";
    private static final String SECOND_ADMIN = "+221774444444";
    private static final String PASSWORD = "Dakar2026";
    private static final byte[] PDF = "%PDF-1.7 essai".getBytes(StandardCharsets.US_ASCII);
    private static final String ADMIN_URL = "/api/v1/admin/parkings/";
    private static final String MINE = "/api/v1/me/establishments/";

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
    private String admin;
    private String secondAdmin;
    private String id;

    @BeforeEach
    void pendingRequest() throws Exception {
        clear();
        account(OWNER, "CLIENT");
        account(ADMIN, "ADMIN");
        account(SECOND_ADMIN, "ADMIN");
        owner = signIn(OWNER);
        admin = signIn(ADMIN);
        secondAdmin = signIn(SECOND_ADMIN);
        id = body(send(post("/api/v1/me/establishments"), owner, information("Parc Fann")))
                .get("id")
                .asString();
    }

    @AfterEach
    void clear() {
        for (String table : new String[] {"notifications", "parking_documents", "parkings", "audit_logs", "users"}) {
            jdbc.sql("DELETE FROM " + table).update();
        }
    }

    @Test
    void fAdm02_pendingRequestsAreListedToAdministratorsOnly() throws Exception {
        mvc.perform(get("/api/v1/admin/inbox").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.pendingParkingCount").value(1))
                .andExpect(jsonPath("$.pendingParkings[0].name").value("Parc Fann"));
        mvc.perform(get("/api/v1/admin/parkings?q=fann").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.totalElements").value(1));
        for (String path : List.of("/api/v1/admin/inbox", "/api/v1/admin/parkings", ADMIN_URL + id)) {
            mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isForbidden());
            mvc.perform(get(path)).andExpect(status().isUnauthorized());
        }
        decide("approve", owner, version(), null).andExpect(status().isForbidden());
    }

    @Test
    void fAdm11_anIncompleteDossierCannotBeApproved() throws Exception {
        document("NINEA");
        document("RCCM");

        decide("approve", admin, version(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DOSSIER_INCOMPLETE"));
        assertThat(column("status")).isEqualTo("EN_ATTENTE_VALIDATION");
    }

    @Test
    void fAdm11_approvalMakesAnOwnerAndTellsThem() throws Exception {
        completeDossier();

        decide("approve", admin, version(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.establishment.status").value("VALIDE"))
                .andExpect(jsonPath("$.establishment.verified").value(false))
                .andExpect(jsonPath("$.establishment.documents[0].status").value("VALIDE"));

        // Le rôle vaut aussitôt, sans se reconnecter.
        mvc.perform(get("/api/v1/me").header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.roles[?(@ == 'OWNER')]").exists());
        assertThat(jdbc.sql("SELECT type || ' ' || channels FROM notifications")
                        .query(String.class)
                        .single())
                .isEqualTo("ESTABLISHMENT_VALIDATED APP,SMS");
        assertThat(audited("ESTABLISHMENT_APPROVED")).isEqualTo(1);
    }

    @Test
    void section96_aRejectedDossierIsCorrectedAndSentBack() throws Exception {
        completeDossier();
        decide("reject", admin, version(), " ").andExpect(status().isBadRequest());
        decide("reject", admin, version(), "NINEA illisible").andExpect(status().isOk());
        mvc.perform(get(MINE + id).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.status").value("REFUSE"))
                .andExpect(jsonPath("$.statusReason").value("NINEA illisible"));
        assertThat(jdbc.sql("SELECT body FROM notifications")
                        .query(String.class)
                        .single())
                .contains("Motif : NINEA illisible");

        // Une seule pièce est retirée puis redéposée ; les autres restent.
        String manager = documentId("CNI_GERANT");
        mvc.perform(delete(MINE + id + "/documents/" + manager).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(status().isNoContent());
        send(post(MINE + id + "/resubmit"), owner, Map.of())
                .andExpect(jsonPath("$.code").value("DOSSIER_INCOMPLETE"));
        document("CNI_GERANT").andExpect(jsonPath("$.documents.length()").value(3));
        send(put(MINE + id), owner, information("Parc Fann Résidence"))
                .andExpect(jsonPath("$.name").value("Parc Fann Résidence"))
                .andExpect(jsonPath("$.slug").value("parc-fann"));
        send(post(MINE + id + "/resubmit"), owner, Map.of())
                .andExpect(jsonPath("$.status").value("EN_ATTENTE_VALIDATION"));

        send(put(MINE + id), owner, information("Autre"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ESTABLISHMENT_LOCKED"));
    }

    @Test
    void fAdm13_suspensionAndBadge() throws Exception {
        completeDossier();
        decide("verify", admin, version(), null).andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));
        decide("approve", admin, version(), null);
        decide("verify", admin, version(), null)
                .andExpect(jsonPath("$.establishment.verified").value(true));
        decide("unverify", admin, version(), "").andExpect(status().isBadRequest());
        decide("unverify", admin, version(), "Contrôle à refaire")
                .andExpect(jsonPath("$.establishment.verified").value(false));
        assertThat(jdbc.sql("SELECT CAST(after AS text) FROM audit_logs WHERE action = 'ESTABLISHMENT_UNVERIFIED'")
                        .query(String.class)
                        .single())
                .contains("Contrôle à refaire");

        decide("suspend", admin, version(), "Plaintes répétées")
                .andExpect(jsonPath("$.establishment.status").value("SUSPENDU"));
        decide("approve", admin, version(), null).andExpect(status().isConflict());
        decide("reactivate", admin, version(), null)
                .andExpect(jsonPath("$.establishment.status").value("VALIDE"));
    }

    @Test
    void fAdm11_aDecisionOnAnOutdatedDossierIsRefused() throws Exception {
        completeDossier();
        long seen = version();
        document("RCCM");

        decide("approve", admin, seen, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONCURRENT_MODIFICATION"));
    }

    /** Verrou optimiste : deux décisions parties de la même fiche, une seule passe. */
    @Test
    void fAdm11_twoSimultaneousDecisionsOnlyOneSucceeds() throws Exception {
        completeDossier();
        for (int attempt = 0; attempt < 5; attempt++) {
            jdbc.sql("UPDATE parkings SET status = 'EN_ATTENTE_VALIDATION'").update();
            jdbc.sql("DELETE FROM notifications").update();
            long seen = version();
            CyclicBarrier together = new CyclicBarrier(2);
            try (var threads = Executors.newFixedThreadPool(2)) {
                var first = threads.submit(() -> {
                    together.await();
                    return decide("approve", admin, seen, null)
                            .andReturn()
                            .getResponse()
                            .getStatus();
                });
                var second = threads.submit(() -> {
                    together.await();
                    return decide("reject", secondAdmin, seen, "Illisible")
                            .andReturn()
                            .getResponse()
                            .getStatus();
                });
                assertThat(List.of(first.get(), second.get())).containsExactlyInAnyOrder(200, 409);
            }
            assertThat(jdbc.sql("SELECT count(*) FROM notifications")
                            .query(Long.class)
                            .single())
                    .isEqualTo(1);
        }
    }

    @Test
    void fAdm11_theManagersIdIsEnoughToApprove() throws Exception {
        jdbc.sql("UPDATE parkings SET ninea = NULL, rccm = NULL").update();
        document("CNI_GERANT");

        decide("approve", admin, version(), null)
                .andExpect(jsonPath("$.establishment.status").value("VALIDE"))
                .andExpect(jsonPath("$.badgeReady").value(false));
        // Le badge demande le NINEA et le RCCM, avec leurs pièces.
        decide("verify", admin, version(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("BADGE_CRITERIA_MISSING"));
    }

    @Test
    void fAdm11_changingTheProofsRemovesTheBadgeAndAsksForANewCheck() throws Exception {
        completeDossier();
        decide("approve", admin, version(), null);
        decide("verify", admin, version(), null)
                .andExpect(jsonPath("$.establishment.verified").value(true));

        document("NINEA")
                .andExpect(jsonPath("$.status").value("VALIDE"))
                .andExpect(jsonPath("$.verified").value(false));

        assertThat(audited("ESTABLISHMENT_BADGE_REMOVED_AUTOMATICALLY")).isEqualTo(1);
        mvc.perform(get("/api/v1/admin/inbox").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.recheckCount").value(1))
                .andExpect(jsonPath("$.rechecks[0].name").value("Parc Fann"));
        decide("dismiss-check", admin, version(), null).andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/inbox").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.recheckCount").value(0));
    }

    @Test
    void fPro02_theOwnerUpdatesTheProfileFreely() throws Exception {
        completeDossier();
        String url = "/api/v1/owner/parkings/" + id;
        // Pas encore propriétaire.
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isForbidden());
        decide("approve", admin, version(), null);
        decide("verify", admin, version(), null);

        send(put(url), owner, profile("Parc Fann Plage", "001", "08:00", "19:00"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Parc Fann Plage"))
                .andExpect(jsonPath("$.slug").value("parc-fann"))
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.acceptsDirectPayment").value(true))
                .andExpect(jsonPath("$.openingHours[0].opensAt").value("08:00"))
                .andExpect(jsonPath("$.services[0]").value("LAVAGE"));
        send(put(url), owner, profile("Parc", "001", "19:00", "08:00")).andExpect(status().isBadRequest());

        // Le NINEA change : appliqué tout de suite, badge retiré, établissement toujours validé.
        send(put(url), owner, profile("Parc Fann Plage", "999", "08:00", "19:00"))
                .andExpect(jsonPath("$.ninea").value("999"))
                .andExpect(jsonPath("$.status").value("VALIDE"))
                .andExpect(jsonPath("$.verified").value(false));
        mvc.perform(get("/api/v1/admin/inbox").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.recheckCount").value(1));
    }

    @Test
    void sec03_onlyTheOwnerOfTheEstablishmentManagesIt() throws Exception {
        completeDossier();
        decide("approve", admin, version(), null);
        String url = "/api/v1/owner/parkings/" + id;
        account("+221775555555", "OWNER");
        String stranger = signIn("+221775555555");

        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, stranger)).andExpect(status().isNotFound());
        send(put(url), stranger, profile("Vol", "001", "08:00", "19:00")).andExpect(status().isNotFound());

        String logo = url + "/logo";
        MockMultipartFile image = new MockMultipartFile(
                "file", "logo.png", "image/png", sn.parkimarket.common.image.TestImages.png(8, 8));
        mvc.perform(multipart(logo).file(image).header(HttpHeaders.AUTHORIZATION, stranger))
                .andExpect(status().isNotFound());
        mvc.perform(multipart(logo).file(image).header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.logo.src").exists());
        mvc.perform(delete(logo).header(HttpHeaders.AUTHORIZATION, owner)).andExpect(status().isNoContent());

        decide("suspend", admin, version(), "Plaintes");
        send(put(url), owner, profile("Parc", "001", "08:00", "19:00"))
                .andExpect(jsonPath("$.code").value("ESTABLISHMENT_LOCKED"));
    }

    private Map<String, Object> profile(String name, String ninea, String opens, String closes) {
        Map<String, Object> information = new java.util.HashMap<>(information(name));
        information.put("ninea", ninea);
        return Map.of(
                "information",
                information,
                "acceptsDirectPayment",
                true,
                "services",
                List.of("LAVAGE"),
                "openingHours",
                List.of(Map.of("day", 1, "opensAt", opens, "closesAt", closes, "closed", false, "allDay", false)));
    }

    @Test
    void fAdm11_theManagersIdIsReplaceableWhileTheEstablishmentStaysOnline() throws Exception {
        completeDossier();
        decide("approve", admin, version(), null);
        decide("verify", admin, version(), null);

        mvc.perform(delete(MINE + id + "/documents/" + documentId("CNI_GERANT"))
                        .header(HttpHeaders.AUTHORIZATION, owner))
                .andExpect(jsonPath("$.code").value("ESTABLISHMENT_LOCKED"));
        document("CNI_GERANT")
                .andExpect(jsonPath("$.status").value("VALIDE"))
                .andExpect(jsonPath("$.verified").value(true));
        mvc.perform(get("/api/v1/admin/inbox").header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.recheckCount").value(1));

        decide("dismiss-check", admin, version(), null)
                .andExpect(jsonPath("$.establishment.verified").value(true))
                .andExpect(jsonPath("$.establishment.documents[?(@.status == 'EN_ATTENTE')]")
                        .isEmpty());
    }

    private void completeDossier() throws Exception {
        document("NINEA");
        document("RCCM");
        document("CNI_GERANT");
    }

    private ResultActions document(String type) throws Exception {
        return mvc.perform(multipart(MINE + id + "/documents")
                .file(new MockMultipartFile("file", "piece.pdf", "application/pdf", PDF))
                .param("type", type)
                .header(HttpHeaders.AUTHORIZATION, owner));
    }

    private String documentId(String type) {
        return jdbc.sql("SELECT CAST(id AS text) FROM parking_documents WHERE type = :type AND deleted_at IS NULL")
                .param("type", type)
                .query(String.class)
                .single();
    }

    private long version() {
        return jdbc.sql("SELECT version FROM parkings").query(Long.class).single();
    }

    private String column(String name) {
        return jdbc.sql("SELECT " + name + " FROM parkings").query(String.class).single();
    }

    private long audited(String action) {
        return jdbc.sql("SELECT count(*) FROM audit_logs WHERE action = :action")
                .param("action", action)
                .query(Long.class)
                .single();
    }

    private ResultActions decide(String action, String token, long version, String reason) throws Exception {
        Map<String, Object> body =
                reason == null ? Map.of("version", version) : Map.of("version", version, "reason", reason);
        return send(post(ADMIN_URL + id + "/" + action), token, body);
    }

    private Map<String, Object> information(String name) {
        String dakar = jdbc.sql("SELECT CAST(id AS text) FROM cities WHERE name = 'Dakar'")
                .query(String.class)
                .single();
        return Map.of(
                "type",
                "PARKING",
                "name",
                name,
                "ninea",
                "001",
                "rccm",
                "SN-1",
                "phone",
                "+221338000000",
                "address",
                "Rue 10",
                "cityId",
                dakar);
    }

    private ResultActions send(
            org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request,
            String token,
            Map<String, Object> body)
            throws Exception {
        return mvc.perform(request.header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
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
