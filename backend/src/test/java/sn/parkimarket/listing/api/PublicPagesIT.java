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
import sn.parkimarket.TestcontainersConfiguration;

/** F-CLI-14, F-CLI-15, RG-04. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PublicPagesIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private String code;

    @BeforeEach
    void oneListing() {
        clear();
        SearchData.establishment(jdbc, "Dakar", "parc-fiche", true);
        SearchData.listing(
                jdbc,
                "parc-fiche",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        jdbc.sql("UPDATE parkings SET ninea = '001234567', address = 'Route de Ouakam'")
                .update();
        code = jdbc.sql("SELECT short_code FROM listings").query(String.class).single();
    }

    @AfterEach
    void clear() {
        SearchData.clear(jdbc);
    }

    @Test
    void fCli14_theListingPageHasTheVehicleTheConditionsAndNoPrivateData() throws Exception {
        mvc.perform(get("/api/v1/public/listings/code/" + code))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicle.modelName").value("Hiace"))
                .andExpect(jsonPath("$.vehicle.categorySlug").value("minibus"))
                .andExpect(jsonPath("$.conditions.minDriverAge").value(21))
                .andExpect(jsonPath("$.rental.pricePerDay").value(40000))
                .andExpect(jsonPath("$.parking.name").value("parc-fiche"))
                .andExpect(jsonPath("$.vehicle.plateNumber").doesNotExist())
                .andExpect(jsonPath("$.parking.phone").doesNotExist())
                .andExpect(jsonPath("$.parking.ninea").doesNotExist());
    }

    @Test
    void fCli15_theEstablishmentPageShowsItsPublicProfile() throws Exception {
        mvc.perform(get("/api/v1/public/parkings/parc-fiche"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.verified").value(true))
                .andExpect(jsonPath("$.address").value("Route de Ouakam"))
                .andExpect(jsonPath("$.phone").doesNotExist());
        mvc.perform(get("/api/v1/public/listings?parking=parc-fiche"))
                .andExpect(jsonPath("$.total").value(1));
        mvc.perform(get("/api/v1/public/listings?parking=autre"))
                .andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void rg04_hiddenPagesAreNotFound() throws Exception {
        for (String[] change : new String[][] {
            {"UPDATE parkings SET status = 'SUSPENDU'", "UPDATE parkings SET status = 'VALIDE'"},
            {"UPDATE users SET status = 'SUSPENDU'", "UPDATE users SET status = 'ACTIF'"},
        }) {
            jdbc.sql(change[0]).update();
            mvc.perform(get("/api/v1/public/listings/code/" + code)).andExpect(status().isNotFound());
            mvc.perform(get("/api/v1/public/parkings/parc-fiche")).andExpect(status().isNotFound());
            jdbc.sql(change[1]).update();
        }
        mvc.perform(get("/api/v1/public/listings/code/inconnu")).andExpect(status().isNotFound());
    }
}
