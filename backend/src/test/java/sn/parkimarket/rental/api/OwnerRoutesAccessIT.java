package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import sn.parkimarket.TestcontainersConfiguration;

/**
 * SEC-03, matrice 2.1 : chaque route de l'espace, appelée par qui n'y a pas droit. Les routes sont lues dans Spring :
 * une route nouvelle qui n'est pas classée ici fait échouer le build.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class OwnerRoutesAccessIT extends MoneyIT {

    /** Gère un autre établissement : il a le rôle, mais aucun droit sur celui testé. */
    private static final String OUTSIDER = "+221775920021";

    /** Gérait cet établissement, accès retiré ; en gère encore un autre, donc garde le rôle. */
    private static final String REMOVED = "+221775920022";

    private enum Kind {
        /** Propriétaire et gestionnaires actifs de l'établissement. */
        OPERATIONS,
        /** Propriétaire de cet établissement seulement : paramètres et gestionnaires. */
        OWNER_OF_PARKING,
        /** Propriétaire, sur ses propres données, sans établissement dans la route : finances. */
        OWNER_SELF,
        /** Propriétaire ou gestionnaire, filtré par personne. */
        WORKSPACE
    }

    private record Route(Kind kind, String body) {}

    private static final String JSON_EMPTY = "{}";
    private static final String MULTIPART = "multipart";

    private static Route ops(String body) {
        return new Route(Kind.OPERATIONS, body);
    }

    private static Route own(String body) {
        return new Route(Kind.OWNER_OF_PARKING, body);
    }

    private static final Route SELF = new Route(Kind.OWNER_SELF, JSON_EMPTY);

    private static final Map<String, Route> ROUTES = Map.ofEntries(
            Map.entry("GET /workspace", new Route(Kind.WORKSPACE, null)),
            // Annonces
            Map.entry("GET /parkings/{pid}/listings", ops(null)),
            Map.entry("POST /listings", ops("{\"vehicleId\":\"{vehicle}\",\"type\":\"LOCATION\",\"content\":{}}")),
            Map.entry("GET /listings/{id}", ops(null)),
            Map.entry("PUT /listings/{id}", ops(JSON_EMPTY)),
            Map.entry("POST /listings/{id}/submit", ops(null)),
            Map.entry("POST /listings/{id}/suspend", ops(null)),
            Map.entry("DELETE /listings/{id}", ops(null)),
            // Véhicules
            Map.entry("GET /parkings/{pid}/vehicles", ops(null)),
            Map.entry("POST /parkings/{pid}/vehicles", ops(JSON_EMPTY)),
            Map.entry("GET /parkings/{pid}/vehicles/import/template", ops(null)),
            Map.entry("GET /parkings/{parkingId}/stats", ops(null)),
            Map.entry("GET /parkings/{pid}/share-links", ops(null)),
            Map.entry("POST /parkings/{pid}/vehicles/import", ops(MULTIPART)),
            Map.entry("POST /parkings/{pid}/vehicles/import/errors", ops(MULTIPART)),
            Map.entry("GET /vehicles/{vid}", ops(null)),
            Map.entry("PUT /vehicles/{vid}", ops(JSON_EMPTY)),
            Map.entry("PUT /vehicles/{vid}/status", ops("{\"status\":\"INACTIF\"}")),
            Map.entry("DELETE /vehicles/{vid}", ops(null)),
            Map.entry("POST /vehicles/{vid}/photos", ops(MULTIPART)),
            Map.entry("PUT /vehicles/{vid}/photos/order", ops("{\"photoIds\":[]}")),
            Map.entry("DELETE /vehicles/{vid}/photos/{photoId}", ops(null)),
            Map.entry("POST /vehicles/{vid}/documents", ops(MULTIPART)),
            Map.entry("DELETE /vehicles/{vid}/documents/{documentId}", ops(null)),
            Map.entry("GET /vehicles/{vid}/documents/{documentId}/content", ops(null)),
            // Maintenance
            Map.entry("GET /vehicles/{vehicleId}/maintenance", ops(null)),
            Map.entry(
                    "POST /vehicles/{vehicleId}/maintenance",
                    ops("{\"start\":\"2035-01-01T08:00\",\"end\":\"2035-01-02T08:00\"}")),
            Map.entry(
                    "PUT /vehicles/{vehicleId}/maintenance/{id}",
                    ops("{\"start\":\"2035-01-01T08:00\",\"end\":\"2035-01-02T08:00\"}")),
            Map.entry("DELETE /vehicles/{vehicleId}/maintenance/{id}", ops(null)),
            // Réservations
            Map.entry("GET /parkings/{parkingId}/reservations", ops(null)),
            Map.entry("GET /parkings/{parkingId}/dashboard", ops(null)),
            Map.entry("GET /parkings/{parkingId}/planning", ops(null)),
            Map.entry("POST /reservations/{id}/accept", ops(null)),
            Map.entry("POST /reservations/{id}/refuse", ops(null)),
            Map.entry("GET /reservations/{id}/extension", ops(null)),
            Map.entry("POST /reservations/{id}/extension/accept", ops(null)),
            Map.entry("POST /reservations/{id}/extension/refuse", ops(null)),
            Map.entry("POST /reservations/{id}/cash-received", ops("{\"amount\":75000}")),
            Map.entry("POST /reservations/{id}/handover", ops(null)),
            Map.entry("POST /reservations/{id}/check-in", ops(MULTIPART)),
            Map.entry("POST /reservations/{id}/check-out", ops(MULTIPART)),
            Map.entry("GET /reservations/{id}/check-out/preview", ops(null)),
            Map.entry("GET /reservations/{id}/return-fees", ops(null)),
            Map.entry("GET /reservations/{id}/disputes", ops(null)),
            Map.entry("POST /reservations/{id}/disputes", ops(MULTIPART)),
            Map.entry("POST /reservations/{id}/disputes/response", ops(MULTIPART)),
            Map.entry("POST /reservations/{id}/deposit-received", ops(null)),
            Map.entry("POST /reservations/{id}/deposit-returned", ops(null)),
            Map.entry("GET /reservations/{id}/inspections", ops(null)),
            Map.entry("POST /reservations/{id}/return", ops(null)),
            Map.entry("POST /reservations/{id}/no-show", ops(null)),
            Map.entry("POST /reservations/{id}/cancel", ops(JSON_EMPTY)),
            Map.entry("GET /reservations/{reservationId}/client", ops(null)),
            Map.entry(
                    "POST /reservations/{reservationId}/client/verify",
                    ops("{\"identityType\":\"CNI\",\"licenseExpiresOn\":\"2099-01-01\"}")),
            // Paramètres
            Map.entry("GET /parkings/{pid}", own(null)),
            Map.entry(
                    "PUT /parkings/{pid}",
                    own("{\"information\":{\"type\":\"PARKING\",\"name\":\"Essai\",\"cityId\":\"{city}\"},"
                            + "\"acceptsDirectPayment\":true,\"openingHours\":[],\"services\":[]}")),
            Map.entry("POST /parkings/{pid}/logo", own(MULTIPART)),
            Map.entry("POST /parkings/{pid}/banner", own(MULTIPART)),
            Map.entry("DELETE /parkings/{pid}/logo", own(null)),
            Map.entry("DELETE /parkings/{pid}/banner", own(null)),
            Map.entry("GET /parkings/{pid}/rental-policy", own(null)),
            Map.entry("PUT /parkings/{pid}/rental-policy", own(JSON_EMPTY)),
            // Messagerie (F-CLI-52)
            Map.entry("GET /parkings/{parkingId}/conversations", ops(null)),
            Map.entry(
                    "POST /parkings/{parkingId}/conversations",
                    ops("{\"reservationId\":\"00000000-0000-0000-0000-000000000001\"}")),
            Map.entry("GET /parkings/{parkingId}/conversations/{id}", ops(null)),
            Map.entry("POST /parkings/{parkingId}/conversations/{id}/messages", ops(MULTIPART)),
            Map.entry("GET /parkings/{parkingId}/conversations/{id}/messages/{messageId}/attachment", ops(null)),
            // Essais et offres (F-PRO-40)
            Map.entry("GET /parkings/{parkingId}/test-drives", ops(null)),
            Map.entry("POST /parkings/{parkingId}/test-drives/{id}/confirm", ops(null)),
            Map.entry("POST /parkings/{parkingId}/test-drives/{id}/refuse", ops(null)),
            Map.entry(
                    "POST /parkings/{parkingId}/test-drives/{id}/propose",
                    ops("{\"proposedAt\":\"2035-01-01T10:00:00Z\"}")),
            Map.entry("GET /parkings/{parkingId}/offers", ops(null)),
            Map.entry("POST /parkings/{parkingId}/offers/{id}/accept", ops(null)),
            Map.entry("POST /parkings/{parkingId}/offers/{id}/refuse", ops(null)),
            Map.entry("POST /parkings/{parkingId}/offers/{id}/counter", ops("{\"amount\":1000}")),
            // Achats (F-PRO-41, F-PRO-42)
            Map.entry("GET /parkings/{parkingId}/purchases", ops(null)),
            Map.entry("GET /parkings/{parkingId}/purchases/{id}/upcoming-rentals", ops(null)),
            Map.entry("GET /parkings/{parkingId}/purchases/{id}/voucher", ops(null)),
            Map.entry("POST /vehicles/{vid}/sold-elsewhere", ops("{\"note\":\"x\"}")),
            Map.entry(
                    "POST /parkings/{parkingId}/purchases/{id}/conclude",
                    ops("{\"online\":false,\"cancelRentals\":false}")),
            Map.entry("POST /parkings/{parkingId}/purchases/{id}/cash-received", ops(null)),
            Map.entry("POST /parkings/{parkingId}/purchases/{id}/handover", ops(null)),
            Map.entry("POST /parkings/{parkingId}/purchases/{id}/desist", ops("{\"reason\":\"x\"}")),
            Map.entry("GET /parkings/{parkingId}/purchase-hold", ops(null)),
            Map.entry("PUT /parkings/{parkingId}/purchase-hold", own("{\"hours\":48}")),
            // Avis (F-PRO-60)
            Map.entry("GET /parkings/{parkingId}/reviews", ops(null)),
            Map.entry("POST /parkings/{parkingId}/reviews/{id}/reply", ops("{\"text\":\"Merci\"}")),
            // Gestionnaires
            Map.entry("GET /parkings/{pid}/closure-check", own(null)),
            Map.entry("POST /parkings/{pid}/close", own("{\"confirmName\":\"x\"}")),
            Map.entry("GET /parkings/{pid}/managers", own(null)),
            Map.entry("POST /parkings/{pid}/managers", own("{\"phone\":\"+221775920099\"}")),
            Map.entry("DELETE /parkings/{pid}/managers/{id}", own(null)),
            // Finances
            Map.entry("GET /parkings", SELF),
            Map.entry("GET /balance", SELF),
            Map.entry("GET /payout-account", SELF),
            Map.entry(
                    "PUT /payout-account",
                    new Route(Kind.OWNER_SELF, "{\"method\":\"WAVE\",\"account\":\"771234567\"}")),
            // Guichet et QR code (F-PRO-35, F-PRO-36)
            Map.entry(
                    "POST /reservations/counter",
                    ops(
                            "{\"listingId\":\"{listing}\",\"start\":\"2030-01-01T10:00:00\",\"end\":\"2030-01-02T10:00:00\",\"phone\":\"+221775920077\"}")),
            Map.entry("POST /parkings/{parkingId}/qr/scan", ops("{\"code\":\"PKM-inconnu\"}")),
            // Places de parking (F-PRO-50 à 53)
            Map.entry("GET /parkings/{pid}/zones", ops(null)),
            Map.entry("POST /parkings/{pid}/zones", ops("{\"name\":\"Zone B\"}")),
            Map.entry("PUT /zones/{zid}", ops("{\"name\":\"Zone C\"}")),
            Map.entry("DELETE /zones/{zid}", ops(null)),
            Map.entry("GET /parkings/{pid}/spots", ops(null)),
            Map.entry(
                    "POST /parkings/{pid}/spots",
                    ops("{\"number\":\"Z1\",\"type\":\"COUVERTE\",\"size\":\"VOITURE\",\"pricePerHour\":500}")),
            Map.entry(
                    "POST /zones/{zid}/spots",
                    ops("{\"number\":\"Z1\",\"type\":\"COUVERTE\",\"size\":\"VOITURE\",\"pricePerHour\":500}")),
            Map.entry(
                    "PUT /spots/{sid}",
                    ops("{\"number\":\"Z1\",\"type\":\"COUVERTE\",\"size\":\"VOITURE\",\"pricePerHour\":500}")),
            Map.entry("PUT /spots/{sid}/status", ops("{\"status\":\"HORS_SERVICE\"}")),
            Map.entry("DELETE /spots/{sid}", ops(null)),
            Map.entry("GET /parkings/{pid}/occupancy", ops(null)),
            Map.entry("GET /parkings/{pid}/spot-bookings", ops(null)),
            Map.entry("POST /spot-bookings/{id}/cash-received", ops("{\"amount\":1000}")),
            Map.entry("POST /spot-bookings/{id}/cancel", ops(null)),
            Map.entry("POST /parkings/{pid}/spot-bookings/scan", ops("{\"code\":\"PKP-inconnu\"}")),
            Map.entry("GET /parkings/{pid}/spot-bookings/by-plate", ops(null)),
            Map.entry("POST /spot-bookings/{id}/entry", ops(null)),
            Map.entry("POST /spot-bookings/{id}/exit", ops(null)),
            Map.entry("GET /reservations/{id}/receipt", ops(null)),
            Map.entry("GET /parkings/{parkingId}/statement", own(null)),
            Map.entry("GET /parkings/{parkingId}/statement.pdf", own(null)),
            Map.entry("GET /settlements/{id}", SELF),
            Map.entry("GET /settlements/{id}/documents/{documentId}", SELF),
            Map.entry("GET /settlements", SELF));

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping mappings;

    private UUID reservation;

    @BeforeEach
    void people() throws Exception {
        clean();
        account(OUTSIDER, "MANAGER");
        account(REMOVED, "MANAGER");
        UUID elsewhere = jdbc.sql("INSERT INTO parkings (owner_id, type, name, slug, phone, city_id, status)"
                        + " SELECT :owner, type, 'Ailleurs', 'ailleurs', phone, city_id, 'VALIDE' FROM parkings"
                        + " WHERE id = :id RETURNING id")
                .param("owner", id(OTHER_OWNER))
                .param("id", parking)
                .query(UUID.class)
                .single();
        attach(elsewhere, OUTSIDER, true);
        attach(elsewhere, REMOVED, true);
        attach(parking, REMOVED, false);
        reservation = UUID.fromString(reserve("ESPECES", 0));
    }

    @AfterEach
    void clean() {
        jdbc.sql("DELETE FROM parking_managers").update();
    }

    private void attach(UUID parkingId, String phone, boolean active) {
        jdbc.sql("INSERT INTO parking_managers (parking_id, phone, user_id, active, invitation_expires_at)"
                        + " VALUES (:parking, :phone, :user, :active, now())")
                .param("parking", parkingId)
                .param("phone", phone)
                .param("user", id(phone))
                .param("active", active)
                .update();
    }

    @Test
    void sec03_everyOwnerRouteIsClassified() {
        Set<String> declared = new TreeSet<>();
        mappings.getHandlerMethods()
                .keySet()
                .forEach(info -> info.getPathPatternsCondition().getPatternValues().stream()
                        .filter(path -> path.startsWith("/api/v1/owner/"))
                        .forEach(path -> info.getMethodsCondition()
                                .getMethods()
                                .forEach(method ->
                                        declared.add(method.name() + " " + path.substring("/api/v1/owner".length())))));
        assertThat(declared).containsExactlyInAnyOrderElementsOf(ROUTES.keySet());
    }

    @Test
    void sec03_anonymousVisitorsAreRefusedEverywhere() throws Exception {
        assertEvery(null, 401, Kind.values());
    }

    @Test
    void sec03_aClientIsRefusedEverywhere() throws Exception {
        assertEvery(token(CLIENT), 403, Kind.values());
    }

    @Test
    void sec03_aManagerOfAnotherEstablishmentFindsNothingToOperate() throws Exception {
        assertEvery(token(OUTSIDER), 404, Kind.OPERATIONS);
    }

    @Test
    void sec03_aRemovedManagerFindsNothingToOperate() throws Exception {
        assertEvery(token(REMOVED), 404, Kind.OPERATIONS);
    }

    @Test
    void sec03_anotherOwnerFindsNothingHere() throws Exception {
        assertEvery(token(OTHER_OWNER), 404, Kind.OPERATIONS, Kind.OWNER_OF_PARKING);
    }

    @Test
    void sec03_aManagerHasNoFinancesNoSettingsAndNoTeam() throws Exception {
        attach(parking, OUTSIDER, true);
        assertEvery(token(OUTSIDER), 403, Kind.OWNER_OF_PARKING, Kind.OWNER_SELF);
    }

    /** Le rôle de propriétaire obtenu ailleurs ne donne pas les paramètres d'un établissement qu'on ne fait que gérer. */
    @Test
    void sec03_anOwnerElsewhereWhoManagesHereStillHasNoSettingsHere() throws Exception {
        attach(parking, OTHER_OWNER, true);
        assertEvery(token(OTHER_OWNER), 404, Kind.OWNER_OF_PARKING);
    }

    /** L'autre sens : les refus ci-dessus ne viennent pas d'une route cassée. */
    @Test
    void sec03_theOwnerAndAnActiveManagerReachTheOperations() throws Exception {
        attach(parking, OUTSIDER, true);
        for (String phone : List.of(OWNER, OUTSIDER)) {
            String session = token(phone);
            for (String key : List.of(
                    "GET /parkings/{pid}/listings",
                    "GET /listings/{id}",
                    "GET /parkings/{pid}/vehicles",
                    "GET /vehicles/{vid}",
                    "GET /vehicles/{vehicleId}/maintenance",
                    "GET /parkings/{parkingId}/reservations",
                    "GET /parkings/{parkingId}/conversations",
                    "GET /parkings/{parkingId}/test-drives",
                    "GET /parkings/{parkingId}/offers",
                    "GET /parkings/{parkingId}/purchases",
                    "GET /parkings/{parkingId}/reviews",
                    "GET /parkings/{parkingId}/purchase-hold",
                    "GET /parkings/{pid}/zones",
                    "GET /parkings/{pid}/spots",
                    "GET /parkings/{pid}/occupancy",
                    "GET /parkings/{pid}/spot-bookings",
                    "GET /reservations/{reservationId}/client",
                    "GET /workspace")) {
                assertThat(call(session, key, ROUTES.get(key)))
                        .as(phone + " " + key)
                        .isEqualTo(200);
            }
        }
    }

    private void assertEvery(String session, int expected, Kind... kinds) throws Exception {
        List<String> wrong = new ArrayList<>();
        int checked = 0;
        for (var entry : ROUTES.entrySet()) {
            if (List.of(kinds).contains(entry.getValue().kind())) {
                checked++;
                int actual = call(session, entry.getKey(), entry.getValue());
                if (actual != expected) {
                    wrong.add(entry.getKey() + " → " + actual);
                }
            }
        }
        assertThat(checked).isPositive();
        assertThat(wrong).as("attendu partout : " + expected).isEmpty();
    }

    private int call(String session, String key, Route route) throws Exception {
        String[] parts = key.split(" ");
        UUID vehicle = jdbc.sql("SELECT id FROM vehicles").query(UUID.class).single();
        String path = "/api/v1/owner"
                + parts[1].replace("{pid}", parking.toString())
                        .replace("{parkingId}", parking.toString())
                        .replace("{vid}", vehicle.toString())
                        .replace("{vehicleId}", vehicle.toString())
                        .replace("{reservationId}", reservation.toString())
                        .replace("/reservations/{id}", "/reservations/" + reservation)
                        .replace("/listings/{id}", "/listings/" + listing)
                        .replace("{id}", UUID.randomUUID().toString())
                        .replace("{zid}", UUID.randomUUID().toString())
                        .replace("{sid}", UUID.randomUUID().toString())
                        .replace("{photoId}", UUID.randomUUID().toString())
                        .replace("{messageId}", UUID.randomUUID().toString())
                        .replace("{documentId}", UUID.randomUUID().toString());
        var builder = MULTIPART.equals(route.body())
                ? multipart(path)
                        .file(new MockMultipartFile("file", "a.png", "image/png", new byte[] {1}))
                        .param("type", "ASSURANCE")
                : request(HttpMethod.valueOf(parts[0]), path);
        if (route.body() != null && !MULTIPART.equals(route.body())) {
            UUID city = jdbc.sql("SELECT city_id FROM parkings LIMIT 1")
                    .query(UUID.class)
                    .single();
            builder.contentType(MediaType.APPLICATION_JSON)
                    .content(route.body()
                            .replace("{vehicle}", vehicle.toString())
                            .replace("{listing}", listing.toString())
                            .replace("{city}", city.toString()));
        }
        if (session != null) {
            builder.header(HttpHeaders.AUTHORIZATION, session);
        }
        return mvc.perform(builder).andReturn().getResponse().getStatus();
    }
}
