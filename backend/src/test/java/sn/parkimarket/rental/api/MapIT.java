package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;

/** F-CLI-13 : la carte reste fermée sans clé, et n'expose que les établissements validés qui ont une position. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MapIT extends SaleSupport {

    private void key(String value) {
        jdbc.sql("UPDATE settings SET value = :v WHERE key = 'map.api_key'")
                .param("v", value)
                .update();
    }

    @Test
    void fCli13_withoutAKeyTheMapIsClosedAndNothingIsExposed() throws Exception {
        key("");
        JsonNode map = getJson("/api/v1/public/map", token(CLIENT));
        assertThat(map.get("enabled").asBoolean()).isFalse();
        assertThat(map.get("points")).isEmpty();
        assertThat(map.has("tileUrl") && !map.get("tileUrl").isNull()).isFalse();
    }

    @Test
    void fCli13_withAKeyOnlyValidatedParkingsWithAPositionAppear() throws Exception {
        key("cle-de-test");
        JsonNode none = getJson("/api/v1/public/map", token(CLIENT));
        assertThat(none.get("enabled").asBoolean()).isTrue();
        assertThat(none.get("tileUrl").asString())
                .contains("apiKey=cle-de-test")
                .doesNotContain("{key}");
        assertThat(none.get("attribution").asString()).contains("OpenStreetMap");
        assertThat(none.get("points")).isEmpty();

        jdbc.sql("UPDATE parkings SET latitude = 14.7, longitude = -17.4").update();
        JsonNode one = getJson("/api/v1/public/map", token(CLIENT));
        assertThat(one.get("points")).hasSize(1);
        assertThat(one.get("points").get(0).get("latitude").asDouble()).isEqualTo(14.7);

        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU'").update();
        assertThat(getJson("/api/v1/public/map", token(CLIENT)).get("points")).isEmpty();
        jdbc.sql("UPDATE parkings SET status = 'VALIDE'").update();
        key("");
    }
}
