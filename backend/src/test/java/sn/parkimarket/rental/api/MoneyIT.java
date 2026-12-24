package sn.parkimarket.rental.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.payment.infrastructure.MockPaymentGateway;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/**
 * Base des tests d'intégration de l'argent (lot 3) : un établissement qui accepte le paiement direct, une location à
 * 25 000 FCFA par jour (3 jours = 75 000), un client, un propriétaire, un administrateur et les gestes courants.
 */
abstract class MoneyIT {

    static final String CLIENT = "+221775920001";
    static final String OWNER = "+221775920002";
    static final String OTHER_OWNER = "+221775920003";
    static final String ADMIN = "+221775920004";
    static final String PASSWORD = "Dakar2026";
    static final LocalDate DAY = LocalDate.now(BusinessTime.ZONE).plusDays(30);

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcClient jdbc;

    @Autowired
    JsonMapper json;

    @Autowired
    UserService users;

    @Autowired
    PasswordEncoder passwordEncoder;

    @Autowired
    MockPaymentGateway gateway;

    UUID owner;
    UUID listing;
    UUID parking;

    @BeforeEach
    void moneyData() throws Exception {
        wipe();
        account(CLIENT, "CLIENT");
        account(OWNER, "OWNER");
        account(OTHER_OWNER, "OWNER");
        account(ADMIN, "ADMIN");
        jdbc.sql("UPDATE users SET birth_date = '1990-01-01', license_date = '2015-01-01'")
                .update();
        owner = id(OWNER);
        SearchData.establishment(jdbc, "Dakar", "parc-argent", true);
        SearchData.listing(
                jdbc,
                "parc-argent",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                25_000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        jdbc.sql("UPDATE parkings SET accepts_cash = true, owner_id = :owner")
                .param("owner", owner)
                .update();
        parking = jdbc.sql("SELECT id FROM parkings").query(UUID.class).single();
        listing = jdbc.sql("SELECT id FROM listings").query(UUID.class).single();
    }

    @AfterEach
    void wipe() {
        jdbc.sql("UPDATE settings SET value = 'false' WHERE key IN ('tracking.google', 'tracking.meta')")
                .update();
        jdbc.sql(
                        "UPDATE settings SET value = '' WHERE key IN ('tracking.gtm_id', 'tracking.ga4_id', 'tracking.meta_pixel_id')")
                .update();
        // Les tables des étapes suivantes (reversements, règlements…) sont vidées si elles existent déjà.
        for (String table : new String[] {
            "marketing_events",
            "rental_dispute_files",
            "rental_disputes",
            "return_fees",
            "inspection_photos",
            "inspections",
            "reports",
            "favorites",
            "reviews",
            "messages",
            "conversations",
            "purchase_holds",
            "price_offers",
            "test_drive_requests",
            "payouts",
            "settlements",
            "commissions",
            "admin_alerts",
            "refunds",
            "payments",
            "payment_webhook_events",
            "search_alert_sends",
            "search_alerts",
            "reservation_extensions",
            "reservations",
            "notifications",
            "notification_preferences",
            "rental_policies",
            "payout_accounts",
            "identity_documents"
        }) {
            if (jdbc.sql("SELECT count(*) FROM information_schema.tables WHERE table_name = :t")
                            .param("t", table)
                            .query(Long.class)
                            .single()
                    > 0) {
                // Les règlements ne se suppriment pas (déclencheur) : on vide la table d'essai d'un coup.
                jdbc.sql((table.equals("settlements")
                                        ? "TRUNCATE TABLE settlement_lines, settlement_documents, "
                                        : "DELETE FROM ")
                                + table)
                        .update();
            }
        }
        SearchData.clear(jdbc);
    }

    // ----- réservations et paiements -----

    ResultActions book(String token, String mode, int dayOffset) throws Exception {
        return book(token, mode, dayOffset, 3);
    }

    ResultActions book(String token, String mode, int dayOffset, int days) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("listingId", listing);
        body.put("start", DAY.plusDays(dayOffset).atTime(8, 0).toString());
        body.put("end", DAY.plusDays(dayOffset + days).atTime(8, 0).toString());
        body.put("withChauffeur", false);
        body.put("paymentMode", mode);
        return mvc.perform(post("/api/v1/me/reservations")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    String reserve(String mode, int dayOffset) throws Exception {
        String body = book(token(CLIENT), mode, dayOffset)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("id").asString();
    }

    /** Réservation en ligne payée : le webhook signé confirme le paiement. */
    String paid(int dayOffset) throws Exception {
        String reservation = reserve("EN_LIGNE", dayOffset);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-" + UUID.randomUUID()))));
        return reservation;
    }

    String pay(String token, String reservationId, String key) throws Exception {
        String body = mvc.perform(post("/api/v1/me/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reservationId", reservationId, "channel", "WAVE"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("reference").asString();
    }

    void webhook(MockPaymentGateway.SignedEvent event) throws Exception {
        mvc.perform(post("/api/v1/webhooks/payments/mock")
                        .header("X-Signature", event.signature())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event.body()))
                .andExpect(status().isOk());
    }

    ResultActions cash(String ownerToken, String reservationId, long amount) throws Exception {
        return mvc.perform(post("/api/v1/owner/reservations/" + reservationId + "/cash-received")
                .header(HttpHeaders.AUTHORIZATION, ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":" + amount + "}"));
    }

    /** Remise du véhicule : seul l'état des lieux de départ la permet (F-PRO-32) ; 6 photos, kilométrage, carburant. */
    ResultActions checkIn(String token, String reservationId) throws Exception {
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                        "/api/v1/owner/reservations/" + reservationId + "/check-in")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("mileage", "45200")
                .param("fuelLevel", "6");
        byte[] photo = sn.parkimarket.common.image.TestImages.jpeg(200, 150);
        for (int i = 0; i < 6; i++) {
            request.file(new org.springframework.mock.web.MockMultipartFile(
                    "photos", "p" + i + ".jpg", "image/jpeg", photo));
        }
        return mvc.perform(request);
    }

    /** Retour du véhicule : seul l'état des lieux de retour le permet (F-PRO-33) ; sans écart, aucun frais. */
    ResultActions giveBack(String token, String reservationId) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                        "/api/v1/owner/reservations/" + reservationId + "/check-out")
                .header(HttpHeaders.AUTHORIZATION, token)
                .param("mileage", "45300")
                .param("fuelLevel", "6"));
    }

    ResultActions action(String token, String path) throws Exception {
        return mvc.perform(post(path).header(HttpHeaders.AUTHORIZATION, token));
    }

    /** Politique de l'établissement : annulation, confirmation automatique, acompte exigé en paiement direct. */
    void policy(String cancellation, Boolean autoConfirm, Integer deposit) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("cancellationPolicy", cancellation);
        body.put("autoConfirm", autoConfirm);
        body.put("directDepositPercent", deposit);
        mvc.perform(put("/api/v1/owner/parkings/" + parking + "/rental-policy")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isOk());
    }

    /** Fait commencer la réservation dans `hours` heures (et finir deux jours plus tard). */
    void startsIn(String reservationId, int hours) {
        jdbc.sql("UPDATE reservations SET start_at = now() + make_interval(hours => :h),"
                        + " end_at = now() + make_interval(hours => :h + 48) WHERE id = CAST(:id AS uuid)")
                .param("h", hours)
                .param("id", reservationId)
                .update();
    }

    /** Identité du client validée par la plateforme (pièce d'identité et permis). */
    void verifyIdentity() {
        for (String type : new String[] {"CNI", "PERMIS"}) {
            jdbc.sql(
                            "INSERT INTO identity_documents (user_id, type, public_id, content_type, status, reviewed_at, expires_on)"
                                    + " SELECT id, :type, 'essai', 'image/png', 'VALIDE', now(), current_date + 3650"
                                    + " FROM users WHERE phone = :phone")
                    .param("type", type)
                    .param("phone", CLIENT)
                    .update();
        }
    }

    String providerRef(String reference) {
        return jdbc.sql("SELECT provider_ref FROM payments WHERE reference = :r")
                .param("r", reference)
                .query(String.class)
                .single();
    }

    String statusOf(String reservationId) {
        return jdbc.sql("SELECT status FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservationId)
                .query(String.class)
                .single();
    }

    String paymentStatus(String reservationId) {
        return jdbc.sql(
                        "SELECT status FROM payments WHERE transaction_id = CAST(:id AS uuid) ORDER BY created_at LIMIT 1")
                .param("id", reservationId)
                .query(String.class)
                .single();
    }

    long count(String sql) {
        return jdbc.sql(sql).query(Number.class).single().longValue();
    }

    UUID id(String phone) {
        return jdbc.sql("SELECT id FROM users WHERE phone = :p")
                .param("p", phone)
                .query(UUID.class)
                .single();
    }

    void account(String phone, String role) {
        users.create(new NewAccount("Awa", "Diop", phone, null, passwordEncoder.encode(PASSWORD), true, false));
        jdbc.sql("UPDATE user_roles SET role = :role WHERE user_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("role", role)
                .param("phone", phone)
                .update();
    }

    String token(String phone) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", phone, "password", PASSWORD))))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }
}
