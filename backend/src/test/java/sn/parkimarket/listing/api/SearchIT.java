package sn.parkimarket.listing.api;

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
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;

/** F-CLI-11, F-CLI-12, RG-04. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SearchIT {

    private static final String URL = "/api/v1/public/listings";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @BeforeEach
    void threeListings() {
        clear();
        SearchData.establishment(jdbc, "Dakar", "parc-dakar", true);
        SearchData.establishment(jdbc, "Thiès", "parc-thies", false);
        // parc, modèle, type, titre, prix, année, carburant, boîte, climatisation, chauffeur
        SearchData.listing(
                jdbc,
                "parc-dakar",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                20000L);
        SearchData.listing(
                jdbc,
                "parc-thies",
                "Yaris",
                "LOCATION",
                "Toyota Yaris 2023",
                20000,
                2023,
                "ESSENCE",
                "AUTOMATIQUE",
                false,
                null);
        SearchData.listing(
                jdbc,
                "parc-dakar",
                "Yaris",
                "VENTE",
                "Toyota Yaris 2018",
                6000000,
                2018,
                "ESSENCE",
                "MANUELLE",
                true,
                null);
    }

    @AfterEach
    void clear() {
        SearchData.clear(jdbc);
    }

    @Test
    void fCli11_theOfferTypeSeparatesRentalFromSale() throws Exception {
        search("")
                .andExpect(jsonPath("$.total").value(2))
                .andExpect(jsonPath("$.pageSize").value(20));
        search("?type=VENTE")
                .andExpect(jsonPath("$.total").value(1))
                .andExpect(jsonPath("$.items[0].price").value(6000000))
                .andExpect(jsonPath("$.items[0].path")
                        .value(org.hamcrest.Matchers.startsWith("/vehicule/toyota-yaris-2018-")));
    }

    @Test
    void fCli11_eachFilterNarrowsTheResults() throws Exception {
        String brand = jdbc.sql("SELECT CAST(id AS text) FROM brands WHERE name = 'Toyota'")
                .query(String.class)
                .single();
        String model = jdbc.sql("SELECT CAST(id AS text) FROM models WHERE name = 'Hiace'")
                .query(String.class)
                .single();
        for (String filter : new String[] {
            "city=dakar",
            "model=" + model,
            "category=minibus",
            "yearMax=2021",
            "priceMin=30000",
            "fuel=DIESEL",
            "gearbox=MANUELLE",
            "seats=7",
            "chauffeur=true",
            "airConditioning=true",
            "q=hiace",
        }) {
            search("?" + filter)
                    .andExpect(jsonPath("$.total").value(1))
                    .andExpect(jsonPath("$.items[0].title").value("Toyota Hiace 2020"));
        }
        search("?brand=" + brand).andExpect(jsonPath("$.total").value(2));
        search("?district=almadies").andExpect(jsonPath("$.total").value(0));
        search("?yearMin=2021").andExpect(jsonPath("$.items[0].title").value("Toyota Yaris 2023"));
        search("?priceMax=25000").andExpect(jsonPath("$.total").value(1));
        search("?q=%25").andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void fCli12_resultsAreSortedAndPaged() throws Exception {
        search("?sort=PRICE_ASC").andExpect(jsonPath("$.items[0].price").value(20000));
        search("?sort=PRICE_DESC").andExpect(jsonPath("$.items[0].price").value(40000));
        search("?page=2")
                .andExpect(jsonPath("$.items").isEmpty())
                .andExpect(jsonPath("$.total").value(2));
        search("?page=0").andExpect(status().isBadRequest());
        search("?sort=NOTE").andExpect(status().isBadRequest());
    }

    @Test
    void rg04_aHiddenListingIsNotFound() throws Exception {
        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU' WHERE slug = 'parc-thies'")
                .update();
        search("").andExpect(jsonPath("$.total").value(1));
    }

    private ResultActions search(String query) throws Exception {
        return mvc.perform(get(java.net.URI.create(URL + query)));
    }
}
