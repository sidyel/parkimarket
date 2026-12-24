package sn.parkimarket.admin.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import tools.jackson.databind.json.JsonMapper;

/** F-ADM-51, SEO-21, SEC-09 : pages de contenu et guides. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ContentPageIT {

    private static final String ADMIN = "+221774500001";
    private static final String CLIENT = "+221774500002";
    private static final String PASSWORD = "Dakar2026";
    private static final String PAGES = "/api/v1/admin/pages";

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

    private String admin;

    @BeforeEach
    void data() throws Exception {
        jdbc.sql("DELETE FROM audit_logs").update();
        jdbc.sql("DELETE FROM users").update();
        account(ADMIN, "ADMIN");
        account(CLIENT, "CLIENT");
        admin = token(ADMIN);
    }

    @AfterEach
    void restore() {
        jdbc.sql(
                        "DELETE FROM content_page_revisions WHERE page_id IN (SELECT id FROM content_pages WHERE kind = 'GUIDE')")
                .update();
        jdbc.sql("DELETE FROM content_pages WHERE kind = 'GUIDE'").update();
        jdbc.sql(
                        "UPDATE content_pages SET published = false, published_at = NULL, revision = 1, body = 'Texte provisoire', title = 'T'")
                .update();
        jdbc.sql("DELETE FROM content_page_revisions WHERE revision > 1").update();
    }

    @Test
    void sec03_onlyAnAdministratorReadsAndWritesPages() throws Exception {
        mvc.perform(get(PAGES)).andExpect(status().isUnauthorized());
        mvc.perform(get(PAGES).header(HttpHeaders.AUTHORIZATION, token(CLIENT))).andExpect(status().isForbidden());
        mvc.perform(post(PAGES)
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Guide\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void fAdm51_theSixPagesExistAsDraftsAndAreHiddenFromThePublic() throws Exception {
        mvc.perform(get(PAGES).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6))
                .andExpect(jsonPath("$[?(@.published == true)]").isEmpty());
        mvc.perform(get("/api/v1/public/pages/cgu")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/public/pages"))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void fAdm51_aPublishedPageIsReadByEveryoneWithItsTextCleaned() throws Exception {
        String id = idOf("cgu");
        save(id, "Conditions", "## Article 1\n\nTexte <script>alert(1)</script> [lien](javascript:x)", true)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revision").value(2));

        String body = mvc.perform(get("/api/v1/public/pages/cgu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Conditions"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        assertThat(body)
                .contains("<h2>Article 1</h2>")
                .doesNotContain("<script")
                .doesNotContain("javascript:");
        mvc.perform(get("/api/v1/public/pages"))
                .andExpect(jsonPath("$.length()").value(1));
        // L'administrateur relit le texte tel qu'il l'a écrit.
        mvc.perform(get(PAGES + "/" + id).header(HttpHeaders.AUTHORIZATION, admin))
                .andExpect(jsonPath("$.body").value(org.hamcrest.Matchers.containsString("<script>")));
    }

    @Test
    void fAdm51_everyChangeKeepsARevisionAndIsJournaledButAnUnchangedTextDoesNot() throws Exception {
        String id = idOf("cgu");
        save(id, "V2", "Texte deux", true).andExpect(jsonPath("$.revision").value(2));
        save(id, "V2", "Texte deux", false).andExpect(jsonPath("$.revision").value(2));
        save(id, "V3", "Texte deux", true).andExpect(jsonPath("$.revision").value(3));

        assertThat(jdbc.sql("SELECT count(*) FROM content_page_revisions WHERE page_id = CAST(:id AS uuid)")
                        .param("id", id)
                        .query(Long.class)
                        .single())
                .isEqualTo(3);
        assertThat(jdbc.sql(
                                "SELECT body FROM content_page_revisions WHERE page_id = CAST(:id AS uuid) AND revision = 2")
                        .param("id", id)
                        .query(String.class)
                        .single())
                .isEqualTo("Texte deux");
        assertThat(jdbc.sql("SELECT count(*) FROM audit_logs WHERE action = 'CONTENT_PAGE_UPDATED'")
                        .query(Long.class)
                        .single())
                .isEqualTo(3);
    }

    @Test
    void seo21_aGuideGetsItsAddressFromTheTitleAndTwoGuidesCannotShareIt() throws Exception {
        create("Louer une voiture à l'aéroport AIBD", null, "Conseils", true)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("louer-une-voiture-a-l-aeroport-aibd"))
                .andExpect(jsonPath("$.kind").value("GUIDE"));
        create("Autre", "louer-une-voiture-a-l-aeroport-aibd", "", false)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("SLUG_TAKEN"));
        // Une adresse déjà prise par l'une des six pages.
        create("CGU", null, "", false).andExpect(status().isConflict());
        create("???", null, "", false).andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/public/pages/louer-une-voiture-a-l-aeroport-aibd"))
                .andExpect(status().isOk());
    }

    @Test
    void fAdm51_titleIsTheOnlyRequiredFieldAndADraftStaysHidden() throws Exception {
        create("Brouillon", null, null, false).andExpect(status().isCreated());
        mvc.perform(post(PAGES)
                        .header(HttpHeaders.AUTHORIZATION, admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/v1/public/pages/brouillon")).andExpect(status().isNotFound());
    }

    @Test
    void seo05_publishedPagesAndGuidesAreInTheSitemapAndDraftsAreNot() throws Exception {
        save(idOf("faq"), "FAQ", "Questions", true).andExpect(status().isOk());
        create("Importer une voiture", null, "Étapes", true).andExpect(status().isCreated());
        create("Guide caché", null, "", false).andExpect(status().isCreated());

        String sitemap = mvc.perform(get("/api/v1/public/sitemap.xml"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(sitemap).contains("/faq</loc>").contains("/guides/importer-une-voiture</loc>");
        assertThat(sitemap).doesNotContain("/cgu</loc>").doesNotContain("guide-cache");
    }

    private String idOf(String slug) {
        return jdbc.sql("SELECT id::text FROM content_pages WHERE slug = :slug")
                .param("slug", slug)
                .query(String.class)
                .single();
    }

    private ResultActions save(String id, String title, String body, boolean published) throws Exception {
        return mvc.perform(put(PAGES + "/" + id)
                .header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("title", title, "body", body, "published", published))));
    }

    private ResultActions create(String title, String slug, String body, boolean published) throws Exception {
        Map<String, Object> request = new java.util.LinkedHashMap<>();
        request.put("title", title);
        request.put("slug", slug);
        request.put("body", body);
        request.put("published", published);
        return mvc.perform(post(PAGES)
                .header(HttpHeaders.AUTHORIZATION, admin)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(request)));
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
