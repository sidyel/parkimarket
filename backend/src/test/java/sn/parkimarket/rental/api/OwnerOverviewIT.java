package sn.parkimarket.rental.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.time.BusinessTime;

/** F-PRO-15, F-PRO-30, F-PRO-60 : maintenance, filtres et planning, tableau de bord. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class OwnerOverviewIT extends MoneyIT {

    private static final String MANAGER = "+221775920031";

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM parking_managers").update();
        jdbc.sql("DELETE FROM maintenance_periods").update();
    }

    private ResultActions as(String phone, String path) throws Exception {
        return mvc.perform(
                get("/api/v1/owner/parkings/" + parking + path).header(HttpHeaders.AUTHORIZATION, token(phone)));
    }

    private UUID vehicle() {
        return jdbc.sql("SELECT id FROM vehicles").query(UUID.class).single();
    }

    private ResultActions maintenance(LocalDate from, LocalDate to) throws Exception {
        return mvc.perform(post("/api/v1/owner/vehicles/" + vehicle() + "/maintenance")
                .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"start\":\"" + from + "T08:00\",\"end\":\"" + to + "T08:00\",\"reason\":\"Vidange\"}"));
    }

    @Test
    void fPro15_aConflictListsEachReservationWithItsIdReferenceDatesAndClient() throws Exception {
        String first = reserve("ESPECES", 0);
        String second = reserve("ESPECES", 10);
        maintenance(DAY, DAY.plusDays(20))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MAINTENANCE_OVERLAP"))
                .andExpect(jsonPath("$.reservations.length()").value(2))
                .andExpect(jsonPath("$.reservations[0].id").value(first))
                .andExpect(jsonPath("$.reservations[0].reference").isNotEmpty())
                .andExpect(jsonPath("$.reservations[0].start").isNotEmpty())
                .andExpect(jsonPath("$.reservations[0].clientName").value("Awa Diop"))
                .andExpect(jsonPath("$.reservations[1].id").value(second));
    }

    @Test
    void fPro15_withoutAConflictTheMaintenanceIsCreated() throws Exception {
        reserve("ESPECES", 0);
        maintenance(DAY.plusDays(10), DAY.plusDays(12)).andExpect(status().isCreated());
    }

    @Test
    void fPro30_filtersByStatusVehicleModeDatesAndReference() throws Exception {
        String cash = reserve("ESPECES", 0);
        paid(10);
        String path = "/reservations";
        as(OWNER, path).andExpect(jsonPath("$.length()").value(2));
        as(OWNER, path + "?paymentMode=ESPECES")
                .andExpect(jsonPath("$.length()").value(1));
        as(OWNER, path + "?status=CONFIRMEE&paymentMode=EN_LIGNE")
                .andExpect(jsonPath("$.length()").value(1));
        as(OWNER, path + "?vehicleId=" + vehicle())
                .andExpect(jsonPath("$.length()").value(2));
        as(OWNER, path + "?vehicleId=" + UUID.randomUUID())
                .andExpect(jsonPath("$.length()").value(0));
        // Une location compte dès qu'elle touche la période : elle va de DAY à DAY + 3.
        as(OWNER, path + "?from=" + DAY.plusDays(2) + "&to=" + DAY.plusDays(2))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(cash));
        as(OWNER, path + "?from=" + DAY.plusDays(5) + "&to=" + DAY.plusDays(8))
                .andExpect(jsonPath("$.length()").value(0));
        as(OWNER, path + "?from=" + DAY.plusDays(8) + "&to=" + DAY.plusDays(5)).andExpect(status().isBadRequest());
        String reference = jdbc.sql("SELECT reference FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", cash)
                .query(String.class)
                .single();
        as(OWNER, path + "?reference=" + reference)
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(cash));
    }

    @Test
    void fPro30_thePlanningShowsReservationsAndMaintenanceOfTheFleetOverTheAskedDays() throws Exception {
        String reservation = reserve("ESPECES", 0);
        maintenance(DAY.plusDays(5), DAY.plusDays(6)).andExpect(status().isCreated());
        as(OWNER, "/planning?from=" + DAY + "&days=7")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicles.length()").value(1))
                .andExpect(jsonPath("$.events.length()").value(2))
                .andExpect(jsonPath("$.events[0].reservationId").value(reservation))
                .andExpect(jsonPath("$.events[0].clientName").value("Awa Diop"))
                .andExpect(jsonPath("$.events[1].reservationId").isEmpty())
                .andExpect(jsonPath("$.events[1].reason").value("Vidange"));
        as(OWNER, "/planning?from=" + DAY.plusDays(4) + "&days=1")
                .andExpect(jsonPath("$.events.length()").value(0));
        as(OWNER, "/planning?days=400").andExpect(status().isBadRequest());
    }

    @Test
    void fPro30_aCancelledReservationLeavesThePlanning() throws Exception {
        String reservation = reserve("ESPECES", 0);
        jdbc.sql("UPDATE reservations SET status = 'ANNULEE_CLIENT'").update();
        as(OWNER, "/planning?from=" + DAY + "&days=7")
                .andExpect(jsonPath("$.events.length()").value(0));
        org.assertj.core.api.Assertions.assertThat(reservation).isNotBlank();
    }

    @Test
    void fPro60_theSecondFigureIsTheCollectedAmountLessTheCommissionAtTheFrozenRate() throws Exception {
        paid(0);
        cash(token(OWNER), reserve("ESPECES", 10), 70_000).andExpect(status().isOk());
        jdbc.sql("ALTER TABLE reservations DISABLE TRIGGER USER").update();
        jdbc.sql(
                        "UPDATE reservations SET commission_rate_bp = CASE payment_mode WHEN 'EN_LIGNE' THEN 1000 ELSE 500 END")
                .update();
        jdbc.sql("ALTER TABLE reservations ENABLE TRIGGER USER").update();

        // 75 000 à 10 % et 70 000 à 5 % : 7 500 + 3 500 de commission.
        as(OWNER, "/dashboard")
                .andExpect(jsonPath("$.revenue").value(145_000))
                .andExpect(jsonPath("$.revenueAfterCommission").value(134_000));
    }

    @Test
    void fPro60_theRevenueIsWhatWasCollectedThisMonthWithoutTheServiceFee() throws Exception {
        paid(0); // 75 000 en ligne, frais de service à 0 dans les données de départ
        cash(token(OWNER), reserve("ESPECES", 10), 70_000).andExpect(status().isOk());
        as(OWNER, "/dashboard")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.revenue").value(145_000));

        // 7 500 de frais de service dans un paiement de 82 500 : ils ne sont pas à l'établissement.
        jdbc.sql("ALTER TABLE reservations DISABLE TRIGGER USER").update();
        jdbc.sql("UPDATE reservations SET service_fee = 7500 WHERE payment_mode = 'EN_LIGNE'")
                .update();
        jdbc.sql("ALTER TABLE reservations ENABLE TRIGGER USER").update();
        jdbc.sql("UPDATE payments SET amount = 82500 WHERE mode = 'EN_LIGNE'").update();
        as(OWNER, "/dashboard").andExpect(jsonPath("$.revenue").value(145_000));

        jdbc.sql("UPDATE payments SET confirmed_at = now() - interval '62 days' WHERE mode = 'EN_LIGNE'")
                .update();
        as(OWNER, "/dashboard").andExpect(jsonPath("$.revenue").value(70_000));
    }

    @Test
    void fPro60_aManagerSeesTheDashboardWithoutAnyRevenue() throws Exception {
        paid(0);
        account(MANAGER, "MANAGER");
        jdbc.sql("INSERT INTO parking_managers (parking_id, phone, user_id, active, invitation_expires_at)"
                        + " VALUES (:parking, :phone, :user, true, now())")
                .param("parking", parking)
                .param("phone", MANAGER)
                .param("user", id(MANAGER))
                .update();
        as(MANAGER, "/dashboard")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vehicles").value(1))
                .andExpect(jsonPath("$.revenue").doesNotHaveJsonPath())
                .andExpect(jsonPath("$.revenueAfterCommission").doesNotHaveJsonPath());
    }

    @Test
    void fPro60_departuresReturnsAndAvailableVehiclesAreThoseOfToday() throws Exception {
        String reservation = paid(0);
        as(OWNER, "/dashboard")
                .andExpect(jsonPath("$.availableVehicles").value(1))
                .andExpect(jsonPath("$.departures.length()").value(0))
                .andExpect(jsonPath("$.returns.length()").value(0));

        LocalDate today = LocalDate.now(BusinessTime.ZONE);
        jdbc.sql("UPDATE reservations SET start_at = CAST(:s AS timestamptz), end_at = CAST(:e AS timestamptz)")
                .param("s", today + "T00:00:00Z")
                .param("e", today.plusDays(2) + "T08:00:00Z")
                .update();
        as(OWNER, "/dashboard")
                .andExpect(jsonPath("$.availableVehicles").value(0))
                .andExpect(jsonPath("$.departures.length()").value(1))
                .andExpect(jsonPath("$.departures[0].id").value(reservation))
                .andExpect(jsonPath("$.departures[0].clientName").value("Awa Diop"))
                .andExpect(jsonPath("$.returns.length()").value(0));

        jdbc.sql("UPDATE reservations SET status = 'EN_COURS', start_at = CAST(:s AS timestamptz),"
                        + " end_at = CAST(:e AS timestamptz)")
                .param("s", today.minusDays(2) + "T08:00:00Z")
                .param("e", today + "T23:59:00Z")
                .update();
        as(OWNER, "/dashboard")
                .andExpect(jsonPath("$.departures.length()").value(0))
                .andExpect(jsonPath("$.returns.length()").value(1))
                .andExpect(jsonPath("$.returns[0].id").value(reservation));
    }

    @Test
    void fPro60_theOccupancyIsTheShareOfRentedVehicleDaysInTheMonth() throws Exception {
        paid(0);
        as(OWNER, "/dashboard").andExpect(jsonPath("$.occupancyPercent").value(0));
        LocalDate first = LocalDate.now(BusinessTime.ZONE).withDayOfMonth(1);
        jdbc.sql("UPDATE reservations SET start_at = CAST(:s AS timestamptz), end_at = CAST(:e AS timestamptz)")
                .param("s", first + "T00:00:00Z")
                .param("e", first.plusDays(10) + "T00:00:00Z")
                .update();
        // Dix jours loués, un seul véhicule.
        as(OWNER, "/dashboard").andExpect(jsonPath("$.occupancyPercent").value(1000 / first.lengthOfMonth()));
    }
}
