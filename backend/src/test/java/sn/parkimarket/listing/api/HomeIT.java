package sn.parkimarket.listing.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import sn.parkimarket.TestcontainersConfiguration;

/** F-CLI-10, SEO-22, RG-04. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class HomeIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @AfterEach
    void clear() {
        SearchData.clear(jdbc);
    }

    @Test
    void fCli10_anEmptyCatalogueGivesAnEmptyHome() throws Exception {
        mvc.perform(get("/api/v1/public/home"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.featured").isEmpty())
                .andExpect(jsonPath("$.parkings").isEmpty())
                .andExpect(jsonPath("$.cities").isEmpty());
    }

    @Test
    void fCli10_theHomeShowsTheLatestListingsPopularEstablishmentsAndCities() throws Exception {
        SearchData.establishment(jdbc, "Dakar", "parc-un", true);
        SearchData.establishment(jdbc, "Thiès", "parc-deux", false);
        SearchData.listing(
                jdbc,
                "parc-un",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        SearchData.listing(
                jdbc,
                "parc-un",
                "Yaris",
                "VENTE",
                "Toyota Yaris 2018",
                6000000,
                2018,
                "ESSENCE",
                "MANUELLE",
                true,
                null);
        SearchData.listing(
                jdbc,
                "parc-deux",
                "Yaris",
                "LOCATION",
                "Toyota Yaris 2023",
                20000,
                2023,
                "ESSENCE",
                "AUTOMATIQUE",
                false,
                null);

        mvc.perform(get("/api/v1/public/home"))
                .andExpect(jsonPath("$.featured.length()").value(2))
                .andExpect(jsonPath("$.featured[0].title").value("Toyota Yaris 2023"))
                .andExpect(jsonPath("$.parkings[0].slug").value("parc-un"))
                .andExpect(jsonPath("$.parkings[0].listings").value(2))
                .andExpect(jsonPath("$.cities[0].slug").value("dakar"))
                .andExpect(jsonPath("$.cities[0].rentals").value(1))
                .andExpect(jsonPath("$.cities[0].sales").value(1));

        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU' WHERE slug = 'parc-un'")
                .update();
        mvc.perform(get("/api/v1/public/home"))
                .andExpect(jsonPath("$.featured.length()").value(1))
                .andExpect(jsonPath("$.parkings.length()").value(1));
    }
}
