package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.listing.api.SearchData;
import tools.jackson.databind.JsonNode;

/** F-CLI-12, F-CLI-13 : « autour de moi », la liste est triée par distance. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DistanceSearchIT extends SaleSupport {

    @org.junit.jupiter.api.BeforeEach
    void farListing() {
        SearchData.establishment(jdbc, "Dakar", "parc-loin", true);
        SearchData.listing(
                jdbc,
                "parc-loin",
                "Corolla",
                "VENTE",
                "Corolla à vendre",
                5_000_000,
                2018,
                "ESSENCE",
                "AUTOMATIQUE",
                true,
                null);
        jdbc.sql("UPDATE parkings SET latitude = 14.70, longitude = -17.45 WHERE slug = 'parc-argent'")
                .update();
        jdbc.sql("UPDATE parkings SET latitude = 14.79, longitude = -16.93 WHERE slug = 'parc-loin'")
                .update();
    }

    JsonNode search(String query) throws Exception {
        return getJson("/api/v1/public/listings?type=VENTE" + query, token(CLIENT));
    }

    @Test
    void fCli13_theNearestEstablishmentComesFirstWithItsDistance() throws Exception {
        JsonNode nearDakar = search("&sort=DISTANCE&lat=14.69&lng=-17.44").get("items");
        assertThat(nearDakar.get(0).get("parkingSlug").asString()).isEqualTo("parc-argent");
        assertThat(nearDakar.get(0).get("distanceKm").asDouble()).isBetween(0.5, 3.0);
        assertThat(nearDakar.get(1).get("distanceKm").asDouble()).isGreaterThan(40.0);

        JsonNode nearThies = search("&sort=DISTANCE&lat=14.79&lng=-16.94").get("items");
        assertThat(nearThies.get(0).get("parkingSlug").asString()).isEqualTo("parc-loin");
    }

    @Test
    void fCli13_withoutAPositionTheListStaysByRecencyAndHasNoDistance() throws Exception {
        JsonNode items = search("&sort=DISTANCE").get("items");
        assertThat(items).hasSize(2);
        assertThat(items.get(0).path("distanceKm").isMissingNode()
                        || items.get(0).get("distanceKm").isNull())
                .isTrue();
        assertThat(search("").get("items").get(0).path("distanceKm").isNull()
                        || search("").get("items").get(0).path("distanceKm").isMissingNode())
                .isTrue();
    }

    @Test
    void fCli13_anEstablishmentWithoutCoordinatesComesLast() throws Exception {
        jdbc.sql("UPDATE parkings SET latitude = NULL, longitude = NULL WHERE slug = 'parc-argent'")
                .update();
        JsonNode items = search("&sort=DISTANCE&lat=14.69&lng=-17.44").get("items");
        assertThat(items.get(0).get("parkingSlug").asString()).isEqualTo("parc-loin");
        assertThat(items.get(1).get("parkingSlug").asString()).isEqualTo("parc-argent");
    }
}
