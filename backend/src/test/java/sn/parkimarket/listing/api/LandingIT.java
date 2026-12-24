package sn.parkimarket.listing.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import sn.parkimarket.TestcontainersConfiguration;

/** SEO-20 : pages ville × catégorie, seuil d'indexation réglable, texte construit sur les vraies données. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class LandingIT {

    private static final String PAGE = "/api/v1/public/landings/location/dakar?category=minibus";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void establishment() {
        clear();
        SearchData.establishment(jdbc, "Dakar", "parc-seo", true);
    }

    @AfterEach
    void clear() {
        SearchData.clear(jdbc);
        jdbc.sql("UPDATE settings SET value = '3' WHERE key = 'seo.city_category.min_listings'")
                .update();
    }

    private void hiace(long price) {
        SearchData.listing(
                jdbc, "parc-seo", "Hiace", "LOCATION", "Hiace " + price, price, 2020, "DIESEL", "MANUELLE", true, null);
    }

    private String sitemap() throws Exception {
        return mvc.perform(get("/api/v1/public/sitemap.xml"))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    @Test
    void seo20_belowTheThresholdThePageExistsButIsNotIndexedNorInTheSitemap() throws Exception {
        hiace(40_000);
        hiace(55_000);

        mvc.perform(get(PAGE))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.listings").value(2))
                .andExpect(jsonPath("$.establishments").value(1))
                .andExpect(jsonPath("$.minPrice").value(40_000))
                .andExpect(jsonPath("$.indexable").value(false));
        assertThat(sitemap()).doesNotContain("/location-minibus/dakar");
    }

    @Test
    void seo20_fromTheThresholdThePageIsIndexedAndInTheSitemap() throws Exception {
        hiace(40_000);
        hiace(55_000);
        hiace(70_000);

        mvc.perform(get(PAGE))
                .andExpect(jsonPath("$.listings").value(3))
                .andExpect(jsonPath("$.indexable").value(true))
                .andExpect(jsonPath("$.path").value("/location-minibus/dakar"));
        assertThat(sitemap()).contains("/location-minibus/dakar");
    }

    @Test
    void seo20_theThresholdComesFromTheSettings() throws Exception {
        hiace(40_000);
        jdbc.sql("UPDATE settings SET value = '1' WHERE key = 'seo.city_category.min_listings'")
                .update();

        mvc.perform(get(PAGE)).andExpect(jsonPath("$.indexable").value(true));
        assertThat(sitemap()).contains("/location-minibus/dakar");
    }

    @Test
    void seo20_theIntroUsesTheRealCountAndStartingPriceSoPagesDiffer() throws Exception {
        hiace(40_000);
        hiace(55_000);
        String two = mvc.perform(get(PAGE)).andReturn().getResponse().getContentAsString();
        hiace(35_000);
        String three = mvc.perform(get(PAGE)).andReturn().getResponse().getContentAsString();

        assertThat(two).contains("2 annonces").contains("40\u00a0000\u00a0FCFA").contains("Minibus");
        assertThat(three).contains("3 annonces").contains("35\u00a0000\u00a0FCFA");
        assertThat(three).isNotEqualTo(two);
    }

    @Test
    void seo20_aSuspendedEstablishmentDoesNotCount() throws Exception {
        hiace(40_000);
        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU'").update();

        mvc.perform(get(PAGE))
                .andExpect(jsonPath("$.listings").value(0))
                .andExpect(jsonPath("$.indexable").value(false))
                .andExpect(jsonPath("$.intro").value(""));
    }

    @Test
    void seo20_anUnknownCityCategoryOrTypeIsNotFound() throws Exception {
        mvc.perform(get("/api/v1/public/landings/location/atlantide?category=minibus"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/public/landings/location/dakar?category=vaisseau"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/public/landings/echange/dakar")).andExpect(status().isNotFound());
        // Une vente n'a pas de page par catégorie (SEO-02).
        mvc.perform(get("/api/v1/public/landings/vente/dakar?category=minibus")).andExpect(status().isNotFound());
    }

    @Test
    void seo02_eachContentHasOneAddressInTheSeo02Format() throws Exception {
        hiace(40_000);
        hiace(55_000);
        hiace(70_000);
        SearchData.listing(
                jdbc,
                "parc-seo",
                "Hiace",
                "VENTE",
                "Hiace à vendre",
                9_000_000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        SearchData.listing(
                jdbc,
                "parc-seo",
                "Hiace",
                "VENTE",
                "Hiace à vendre 2",
                9_500_000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        SearchData.listing(
                jdbc,
                "parc-seo",
                "Hiace",
                "VENTE",
                "Hiace à vendre 3",
                9_700_000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);

        mvc.perform(get("/api/v1/public/landings/location/dakar"))
                .andExpect(jsonPath("$.path").value("/location-voiture/dakar"))
                .andExpect(jsonPath("$.listings").value(3));
        mvc.perform(get("/api/v1/public/landings/vente/dakar"))
                .andExpect(jsonPath("$.path").value("/voiture-a-vendre/dakar"));
        String xml = sitemap();
        assertThat(xml)
                .contains("<loc>http://localhost:4200/location-voiture/dakar</loc>")
                .contains("<loc>http://localhost:4200/location-minibus/dakar</loc>")
                .contains("<loc>http://localhost:4200/voiture-a-vendre/dakar</loc>")
                .doesNotContain("/location/")
                .doesNotContain("/vente/");
    }
}
