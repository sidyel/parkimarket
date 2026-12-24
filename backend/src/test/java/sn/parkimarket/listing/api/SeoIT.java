package sn.parkimarket.listing.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import sn.parkimarket.TestcontainersConfiguration;

/** SEO-03, SEO-05. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SeoIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private String code;

    @BeforeEach
    void oneListing() {
        clear();
        SearchData.establishment(jdbc, "Dakar", "parc-seo", true);
        SearchData.listing(
                jdbc,
                "parc-seo",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        code = jdbc.sql("SELECT short_code FROM listings").query(String.class).single();
    }

    @AfterEach
    void clear() {
        SearchData.clear(jdbc);
        jdbc.sql("UPDATE settings SET value = 'http://localhost:4200' WHERE key = 'seo.site_url'")
                .update();
        jdbc.sql("UPDATE settings SET value = '3' WHERE key = 'seo.city_category.min_listings'")
                .update();
    }

    @Test
    void seo05_theSitemapListsOnlyVisiblePages() throws Exception {
        // SEO-20 : une seule annonce ici ; le seuil est abaissé pour que la page ville entre dans le plan.
        jdbc.sql("UPDATE settings SET value = '1' WHERE key = 'seo.city_category.min_listings'")
                .update();
        String xml = mvc.perform(get("/api/v1/public/sitemap.xml"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(xml)
                .contains("<loc>http://localhost:4200/vehicule/toyota-hiace-2020-" + code + "</loc>")
                .contains("<loc>http://localhost:4200/etablissement/parc-seo</loc>")
                .contains("<loc>http://localhost:4200/location-voiture/dakar</loc>")
                .contains("<lastmod>")
                .doesNotContain("/admin");

        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU'").update();
        assertThat(mvc.perform(get("/api/v1/public/sitemap.xml"))
                        .andReturn()
                        .getResponse()
                        .getContentAsString())
                .doesNotContain("/vehicule/")
                .doesNotContain("/etablissement/");
    }

    @Test
    void seo05_robotsBlocksPrivateAreasAndPointsToTheSitemap() throws Exception {
        String robots = mvc.perform(get("/api/v1/public/robots.txt"))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(robots)
                .contains("Disallow: /admin")
                .contains("Disallow: /api")
                .contains("Disallow: /espace")
                .contains("Disallow: /mon-compte")
                .contains("Disallow: /mes-etablissements")
                .contains("Disallow: /etablissements/demande")
                .contains("Disallow: /connexion")
                .contains("Disallow: /inscription")
                .contains("Disallow: /verification")
                .contains("Disallow: /mot-de-passe-oublie")
                .contains("Disallow: /changer-mot-de-passe")
                .contains("Sitemap: http://localhost:4200/sitemap.xml");
    }

    @Test
    void seo03_templatesAreReadByEveryoneAndChangedOnlyByAnAdministrator() throws Exception {
        mvc.perform(get("/api/v1/public/seo"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.templates['listing_rent.title']")
                        .value(org.hamcrest.Matchers.containsString("{titre}")));
        mvc.perform(put("/api/v1/admin/seo")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"siteUrl\":\"https://parkimarket.sn\"}"))
                .andExpect(status().isUnauthorized());
    }
}
