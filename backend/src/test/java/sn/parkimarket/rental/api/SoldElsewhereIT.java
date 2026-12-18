package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import tools.jackson.databind.JsonNode;

/** F-PRO-43, 8.5 : vente hors plateforme, sans commission, avec alerte après un essai ou une offre. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SoldElsewhereIT extends SaleSupport {

    UUID vehicle() {
        return jdbc.sql("SELECT vehicle_id FROM listings WHERE id = :id")
                .param("id", sale)
                .query(UUID.class)
                .single();
    }

    JsonNode declare(String token, int expected) throws Exception {
        return send(
                "/api/v1/owner/vehicles/" + vehicle() + "/sold-elsewhere",
                token,
                Map.of("note", "Vendu à un voisin"),
                expected);
    }

    @Test
    void fPro43_theListingsCloseTheVehicleIsSoldAndNoCommissionIsDue() throws Exception {
        JsonNode result = declare(token(OWNER), 200);

        assertThat(result.get("reviewed").asBoolean()).isFalse();
        assertThat(jdbc.sql("SELECT status FROM listings WHERE id = :id")
                        .param("id", sale)
                        .query(String.class)
                        .single())
                .isEqualTo("ARCHIVEE");
        assertThat(jdbc.sql("SELECT status FROM vehicles WHERE id = :id")
                        .param("id", vehicle())
                        .query(String.class)
                        .single())
                .isEqualTo("VENDU");
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'SALE_OFF_PLATFORM'"))
                .isZero();
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'VEHICLE_SOLD_ELSEWHERE'"))
                .isEqualTo(1);
        declare(token(OWNER), 409);
    }

    @Test
    void s8_5_aSaleElsewhereAfterATestDriveOfAPlatformClientAlertsTheAdmin() throws Exception {
        drive(2);
        JsonNode result = declare(token(OWNER), 200);
        assertThat(result.get("reviewed").asBoolean()).isTrue();
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'SALE_OFF_PLATFORM'"))
                .isEqualTo(1);
    }

    @Test
    void s8_5_aSaleElsewhereAfterAnOfferAlertsTheAdmin() throws Exception {
        offer(7_000_000);
        assertThat(declare(token(OWNER), 200).get("reviewed").asBoolean()).isTrue();
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'SALE_OFF_PLATFORM'"))
                .isEqualTo(1);
    }

    @Test
    void fPro43_aVehicleBlockedByAClientCannotBeDeclaredSoldElsewhere() throws Exception {
        jdbc.sql("""
                        INSERT INTO purchase_holds (client_id, listing_id, parking_id, vehicle_id, listed_price, price,
                            deposit_amount, status, commission_rate_bp, expires_at)
                        SELECT u.id, l.id, l.parking_id, l.vehicle_id, 8000000, 8000000, 0, 'BLOQUEE', 300, now() + interval '1 day'
                        FROM listings l, users u WHERE l.id = :id AND u.phone = :phone
                        """).param("id", sale).param("phone", CLIENT).update();
        declare(token(OWNER), 409);
    }

    @Test
    void sec_onlyTheEstablishmentOfTheVehicleCanDeclareIt() throws Exception {
        declare(token(CLIENT), 403);
        declare(token(OTHER_OWNER), 404);
    }
}
