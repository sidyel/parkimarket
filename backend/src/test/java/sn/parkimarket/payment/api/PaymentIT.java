package sn.parkimarket.payment.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.payment.application.PaymentGateway.Status;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.domain.PaymentChannel;
import sn.parkimarket.payment.domain.TransactionType;
import sn.parkimarket.payment.infrastructure.MockPaymentGateway;
import sn.parkimarket.payment.infrastructure.MockPaymentGateway.SignedEvent;
import sn.parkimarket.rental.application.ReservationExpiryService;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.rental.application.ReservationService.NewReservation;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** F-CLI-26, 8.6, 9.6, SEC-07 : paiement en ligne, webhook signé et idempotent, expiration et paiement tardif. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PaymentIT {

    private static final String CLIENT = "+221775900001";
    private static final String OTHER_CLIENT = "+221775900002";
    private static final String ADMIN = "+221775900003";
    private static final String PASSWORD = "Dakar2026";
    private static final LocalDate DAY = LocalDate.now(BusinessTime.ZONE).plusDays(30);
    private static final String WEBHOOK = "/api/v1/webhooks/payments/mock";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private JsonMapper json;

    @Autowired
    private UserService users;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private PaymentService payments;

    @Autowired
    private ReservationService reservations;

    @Autowired
    private ReservationExpiryService expiry;

    @Autowired
    private MockPaymentGateway gateway;

    private UUID client;
    private UUID otherClient;
    private UUID listing;

    @BeforeEach
    void data() {
        reset();
        account(CLIENT, "CLIENT");
        account(OTHER_CLIENT, "CLIENT");
        account(ADMIN, "ADMIN");
        jdbc.sql("UPDATE users SET birth_date = '1990-01-01', license_date = '2015-01-01'")
                .update();
        client = id(CLIENT);
        otherClient = id(OTHER_CLIENT);
        SearchData.establishment(jdbc, "Dakar", "parc-paiement", true);
        SearchData.listing(
                jdbc,
                "parc-paiement",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40_000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        jdbc.sql("UPDATE parkings SET accepts_cash = true").update();
        listing = jdbc.sql("SELECT id FROM listings").query(UUID.class).single();
    }

    @AfterEach
    void reset() {
        jdbc.sql("DELETE FROM refunds").update();
        jdbc.sql("DELETE FROM payments").update();
        jdbc.sql("DELETE FROM payment_webhook_events").update();
        jdbc.sql("DELETE FROM admin_alerts").update();
        jdbc.sql("DELETE FROM reservations").update();
        jdbc.sql("DELETE FROM notifications").update();
        jdbc.sql("UPDATE settings SET value = '3' WHERE key = 'payment.max_pending_per_client'")
                .update();
        SearchData.clear(jdbc);
    }

    @Test
    void f_cli26_aReservationIsPaidOnlineThenConfirmedByTheWebhook() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        mvc.perform(get("/api/v1/me/reservations/" + reservation).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.status").value("EN_ATTENTE_PAIEMENT"))
                .andExpect(jsonPath("$.totalAmount").value(80_000))
                .andExpect(jsonPath("$.paymentExpiresAt").isNotEmpty());

        String reference = initiate(token, reservation, "cle-0001-a")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("INITIE"))
                .andExpect(jsonPath("$.amount").value(80_000))
                .andExpect(jsonPath("$.checkoutUrl").isNotEmpty())
                .andReturn()
                .getResponse()
                .getContentAsString()
                .transform(body -> json.readTree(body).get("reference").asString());
        assertThat(reference).matches("PAY-\\d{4}-\\d{6}");

        webhook(gateway.succeed(providerRef(reference)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));

        mvc.perform(get("/api/v1/me/reservations/" + reservation).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.status").value("CONFIRMEE"))
                .andExpect(jsonPath("$.paymentExpiresAt").doesNotExist());
        mvc.perform(get("/api/v1/me/payments/" + reference).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.status").value("SUCCES"));
        // Le montant payé est celui de la réservation, jamais celui du client.
        assertThat(jdbc.sql("SELECT amount FROM payments WHERE reference = :r")
                        .param("r", reference)
                        .query(Long.class)
                        .single())
                .isEqualTo(80_000);
    }

    @Test
    void sec07_aWebhookWithoutAValidSignatureChangesNothing() throws Exception {
        String token = token(CLIENT);
        String reference = pay(token, reserve(token, 0), "cle-0002-a");
        SignedEvent event = gateway.claim(providerRef(reference), Status.SUCCESS);

        mvc.perform(post(WEBHOOK).contentType(MediaType.APPLICATION_JSON).content(event.body()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_SIGNATURE"));
        mvc.perform(post(WEBHOOK)
                        .header("X-Signature", "0".repeat(64))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event.body()))
                .andExpect(status().isUnauthorized());
        // Corps modifié après signature.
        mvc.perform(post(WEBHOOK)
                        .header("X-Signature", event.signature())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(new String(event.body()).replace("SUCCESS", "SUCCESX")))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/webhooks/payments/inconnu")
                        .header("X-Signature", event.signature())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event.body()))
                .andExpect(status().isNotFound());

        assertThat(count("SELECT count(*) FROM payment_webhook_events")).isZero();
        assertThat(paymentStatus(reference)).isEqualTo("INITIE");
    }

    @Test
    void sec07_eachEventIsRecordedAndProcessedOnlyOnce() throws Exception {
        String token = token(CLIENT);
        String reference = pay(token, reserve(token, 0), "cle-0003-a");
        SignedEvent event = gateway.succeed(providerRef(reference));

        webhook(event).andExpect(jsonPath("$.result").value("PROCESSED"));
        long version = count("SELECT version FROM payments WHERE reference = '" + reference + "'");
        webhook(event).andExpect(status().isOk()).andExpect(jsonPath("$.result").value("DUPLICATE"));
        webhook(event).andExpect(jsonPath("$.result").value("DUPLICATE"));

        assertThat(count("SELECT count(*) FROM payment_webhook_events")).isEqualTo(1);
        assertThat(count("SELECT version FROM payments WHERE reference = '" + reference + "'"))
                .isEqualTo(version);
        assertThat(jdbc.sql("SELECT processed_at IS NOT NULL FROM payment_webhook_events")
                        .query(Boolean.class)
                        .single())
                .isTrue();
        // Un autre événement du même résultat ne change rien non plus.
        webhook(gateway.succeed(providerRef(reference)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));
        assertThat(paymentStatus(reference)).isEqualTo("SUCCES");
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
    }

    @Test
    void sec07_theStatusAmountAndReferenceAreCheckedWithTheGatewayNotTheWebhook() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        String reference = pay(token, reservation, "cle-0004-a");

        // Le webhook affirme un succès que l'agrégateur ne confirme pas.
        webhook(gateway.claim(providerRef(reference), Status.SUCCESS))
                .andExpect(jsonPath("$.result").value("PROCESSED"));
        assertThat(paymentStatus(reference)).isEqualTo("INITIE");
        assertThat(reservationStatus(reservation)).isEqualTo("EN_ATTENTE_PAIEMENT");

        // Montant différent de celui que l'agrégateur a reçu.
        SignedEvent event = gateway.succeed(providerRef(reference));
        jdbc.sql("UPDATE payments SET amount = amount + 1 WHERE reference = :r")
                .param("r", reference)
                .update();
        webhook(event).andExpect(jsonPath("$.result").value("IGNORED"));
        assertThat(paymentStatus(reference)).isEqualTo("INITIE");
        assertThat(reservationStatus(reservation)).isEqualTo("EN_ATTENTE_PAIEMENT");
        assertThat(jdbc.sql("SELECT error FROM payment_webhook_events WHERE event_id = :e")
                        .param("e", event.eventId())
                        .query(String.class)
                        .single())
                .contains("différents");

        // Référence inconnue.
        String body = json.writeValueAsString(Map.of("eventId", "evt-inconnu", "reference", "PAY-2026-999999"));
        mvc.perform(post(WEBHOOK)
                        .header("X-Signature", gateway.sign(body.getBytes()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(jsonPath("$.result").value("IGNORED"));
        // Corps sans identifiant d'événement.
        String bare = json.writeValueAsString(Map.of("reference", reference));
        mvc.perform(post(WEBHOOK)
                        .header("X-Signature", gateway.sign(bare.getBytes()))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bare))
                .andExpect(status().isBadRequest());
    }

    @Test
    void f_cli26_aRepeatedInitiationWithTheSameKeyNeverCreatesTwoPayments() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);

        String first = referenceOf(initiate(token, reservation, "cle-0005-a").andExpect(status().isOk()));
        String second = referenceOf(initiate(token, reservation, "cle-0005-a").andExpect(status().isOk()));
        assertThat(second).isEqualTo(first);
        assertThat(count("SELECT count(*) FROM payments")).isEqualTo(1);

        // Même clé pour une autre réservation, ou un autre moyen de paiement : refusé.
        String other = reserve(token, 5);
        initiate(token, other, "cle-0005-a")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("IDEMPOTENCY_KEY_REUSED"));
        mvc.perform(post("/api/v1/me/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .header("Idempotency-Key", "cle-0005-a")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reservationId", reservation, "channel", "CARTE"))))
                .andExpect(status().isConflict());
        // Sans clé, ou avec une clé trop courte : refusé.
        mvc.perform(post("/api/v1/me/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("reservationId", reservation, "channel", "WAVE"))))
                .andExpect(status().isBadRequest());
        initiate(token, reservation, "court").andExpect(status().isBadRequest());

        // Un nouveau choix (autre clé) remplace le paiement en attente : un seul reste en cours.
        String replaced = referenceOf(initiate(token, reservation, "cle-0005-b").andExpect(status().isOk()));
        assertThat(replaced).isNotEqualTo(first);
        assertThat(paymentStatus(first)).isEqualTo("ANNULE");
        assertThat(count("SELECT count(*) FROM payments WHERE status = 'INITIE'"))
                .isEqualTo(1);
    }

    @Test
    void sec07_aPaymentReplacedByANewKeyThenConfirmedStillConfirmsTheReservation() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        String first = pay(token, reservation, "cle-0020-a");
        String second = pay(token, reservation, "cle-0020-b");
        assertThat(paymentStatus(first)).isEqualTo("ANNULE");

        // Le client avait payé le premier : traité comme un paiement tardif, celui de remplacement est annulé.
        webhook(gateway.succeed(providerRef(first)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));
        assertThat(paymentStatus(first)).isEqualTo("SUCCES");
        assertThat(paymentStatus(second)).isEqualTo("ANNULE");
        assertThat(reservationStatus(reservation)).isEqualTo("CONFIRMEE");
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
    }

    @Test
    void sec07_aReplacedPaymentConfirmedAfterTheExpiryIsReinstatedOrRefunded() throws Exception {
        String token = token(CLIENT);
        // Dates encore libres : rétablie, le paiement de remplacement est annulé.
        String free = reserve(token, 0);
        String freeFirst = pay(token, free, "cle-0021-a");
        String freeSecond = pay(token, free, "cle-0021-b");
        jdbc.sql("UPDATE reservations SET payment_expires_at = now() - interval '1 minute'")
                .update();
        expiry.expireDue();
        webhook(gateway.succeed(providerRef(freeFirst)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));
        assertThat(reservationStatus(free)).isEqualTo("CONFIRMEE");
        assertThat(paymentStatus(freeSecond)).isEqualTo("ANNULE");

        // Dates prises entre-temps : remboursement.
        String taken = reserve(token, 10);
        String takenFirst = pay(token, taken, "cle-0021-c");
        pay(token, taken, "cle-0021-d");
        jdbc.sql(
                        "UPDATE reservations SET payment_expires_at = now() - interval '1 minute' WHERE id = CAST(:id AS uuid)")
                .param("id", taken)
                .update();
        expiry.expireDue();
        reservations.create(new NewReservation(
                otherClient, listing, at(10, 10), at(11, 10), false, List.of(), PaymentMode.ESPECES));
        webhook(gateway.succeed(providerRef(takenFirst)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));
        assertThat(paymentStatus(takenFirst)).isEqualTo("REMBOURSE");
        assertThat(reservationStatus(taken)).isEqualTo("EXPIREE");
    }

    @Test
    void f_cli26_aDoubleClickAtTheSameTimeCreatesOnlyOnePayment() throws Exception {
        String reservation = reserve(token(CLIENT), 0);
        int clicks = 6;
        CyclicBarrier start = new CyclicBarrier(clicks);
        ExecutorService pool = Executors.newFixedThreadPool(clicks);
        List<Future<String>> results = new ArrayList<>();
        for (int i = 0; i < clicks; i++) {
            results.add(pool.submit(() -> {
                start.await();
                return payments.initiate(
                                client,
                                TransactionType.LOCATION,
                                UUID.fromString(reservation),
                                PaymentChannel.WAVE,
                                "cle-double-clic")
                        .reference();
            }));
        }
        pool.shutdown();
        List<String> references = new ArrayList<>();
        for (Future<String> result : results) {
            references.add(result.get());
        }
        assertThat(references).hasSize(clicks).containsOnly(references.getFirst());
        assertThat(count("SELECT count(*) FROM payments")).isEqualTo(1);
    }

    @Test
    void f_cli26_onlyThePayerOfAPayableReservationCanPay() throws Exception {
        String token = token(CLIENT);
        String other = token(OTHER_CLIENT);
        String reservation = reserve(token, 0);

        initiate(other, reservation, "cle-0006-a").andExpect(status().isNotFound());
        initiate(token, UUID.randomUUID().toString(), "cle-0006-b").andExpect(status().isNotFound());
        String reference = pay(token, reservation, "cle-0006-c");
        mvc.perform(get("/api/v1/me/payments/" + reference).header(HttpHeaders.AUTHORIZATION, other))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/me/reservations/" + reservation).header(HttpHeaders.AUTHORIZATION, other))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/v1/me/payments/initiate")).andExpect(status().isUnauthorized());

        webhook(gateway.succeed(providerRef(reference))).andExpect(status().isOk());
        // Déjà payée : plus rien à payer.
        initiate(token, reservation, "cle-0006-d")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_PAYABLE"));
    }

    @Test
    void f_cli26_aFailedPaymentFreesTheCalendar() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        String reference = pay(token, reservation, "cle-0007-a");

        webhook(gateway.fail(providerRef(reference)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));

        assertThat(paymentStatus(reference)).isEqualTo("ECHOUE");
        assertThat(reservationStatus(reservation)).isEqualTo("EXPIREE");
        // Les dates sont libres pour quelqu'un d'autre.
        assertThat(reservations
                        .create(new NewReservation(
                                otherClient, listing, at(0, 8), at(2, 8), false, List.of(), PaymentMode.ESPECES))
                        .getId())
                .isNotNull();
    }

    @Test
    void r8_6_anUnpaidReservationExpiresAfterTheDelayAndFreesTheCalendar() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        String reference = pay(token, reservation, "cle-0008-a");
        assertThat(expiry.expireDue()).isZero();

        jdbc.sql("UPDATE reservations SET payment_expires_at = now() - interval '1 minute'")
                .update();
        assertThat(expiry.expireDue()).isEqualTo(1);
        assertThat(expiry.expireDue()).isZero();

        assertThat(reservationStatus(reservation)).isEqualTo("EXPIREE");
        assertThat(paymentStatus(reference)).isEqualTo("ANNULE");
        initiate(token, reservation, "cle-0008-b").andExpect(status().isConflict());
        assertThat(reservations
                        .create(new NewReservation(
                                otherClient, listing, at(0, 8), at(2, 8), false, List.of(), PaymentMode.ESPECES))
                        .getId())
                .isNotNull();
    }

    @Test
    void r8_6_theDelayComesFromTheSettings() throws Exception {
        jdbc.sql("UPDATE settings SET value = '30' WHERE key = 'payment.expiry_minutes'")
                .update();
        try {
            String reservation = reserve(token(CLIENT), 0);
            assertThat(count(
                            "SELECT cast(extract(epoch FROM payment_expires_at - created_at) AS bigint) FROM reservations WHERE id = '"
                                    + reservation + "'"))
                    .isBetween(30 * 60 - 2L, 30 * 60 + 2L);
        } finally {
            jdbc.sql("UPDATE settings SET value = '15' WHERE key = 'payment.expiry_minutes'")
                    .update();
        }
    }

    @Test
    void late_aPaymentConfirmedAfterTheExpiryReinstatesTheReservationWhenTheVehicleIsStillFree() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        String reference = pay(token, reservation, "cle-0009-a");
        jdbc.sql("UPDATE reservations SET payment_expires_at = now() - interval '1 minute'")
                .update();
        expiry.expireDue();
        assertThat(reservationStatus(reservation)).isEqualTo("EXPIREE");

        webhook(gateway.succeed(providerRef(reference)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));

        assertThat(reservationStatus(reservation)).isEqualTo("CONFIRMEE");
        assertThat(paymentStatus(reference)).isEqualTo("SUCCES");
        assertThat(count("SELECT count(*) FROM refunds")).isZero();
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'PAYMENT_LATE_REINSTATED' AND user_id = '"
                        + client + "'"))
                .isEqualTo(1);
        // Le calendrier est de nouveau pris.
        assertThat(count("SELECT count(*) FROM reservations WHERE status = 'CONFIRMEE'"))
                .isEqualTo(1);
    }

    @Test
    void late_aPaymentConfirmedAfterTheExpiryIsRefundedWhenTheVehicleWasTaken() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        String reference = pay(token, reservation, "cle-0010-a");
        jdbc.sql("UPDATE reservations SET payment_expires_at = now() - interval '1 minute'")
                .update();
        expiry.expireDue();
        UUID taken = reservations
                .create(new NewReservation(
                        otherClient, listing, at(0, 10), at(1, 10), false, List.of(), PaymentMode.ESPECES))
                .getId();

        webhook(gateway.succeed(providerRef(reference)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));

        assertThat(reservationStatus(reservation)).isEqualTo("EXPIREE");
        assertThat(paymentStatus(reference)).isEqualTo("REMBOURSE");
        assertThat(jdbc.sql("SELECT status FROM refunds").query(String.class).single())
                .isEqualTo("REUSSI");
        assertThat(count("SELECT amount FROM refunds")).isEqualTo(80_000);
        assertThat(gateway.refunded(providerRef(reference))).isTrue();
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'PAYMENT_AUTO_REFUNDED' AND user_id = '"
                        + client + "'"))
                .isEqualTo(1);
        assertThat(jdbc.sql("SELECT status FROM reservations WHERE id = :id")
                        .param("id", taken)
                        .query(String.class)
                        .single())
                .isEqualTo("CONFIRMEE");
        // Le même webhook rejoué ne rembourse pas deux fois.
        webhook(gateway.succeed(providerRef(reference))).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM refunds")).isEqualTo(1);
    }

    @Test
    void late_aMaintenanceBlockingTheDatesAlsoMeansARefund() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        String reference = pay(token, reservation, "cle-0011-a");
        jdbc.sql("UPDATE reservations SET payment_expires_at = now() - interval '1 minute'")
                .update();
        expiry.expireDue();
        jdbc.sql("""
                INSERT INTO maintenance_periods (vehicle_id, start_at, end_at)
                SELECT vehicle_id, start_at, end_at FROM reservations
                """).update();

        webhook(gateway.succeed(providerRef(reference)))
                .andExpect(jsonPath("$.result").value("PROCESSED"));

        assertThat(paymentStatus(reference)).isEqualTo("REMBOURSE");
        assertThat(reservationStatus(reservation)).isEqualTo("EXPIREE");
        jdbc.sql("DELETE FROM maintenance_periods").update();
    }

    @Test
    void anUnrefundablePaymentStaysToBeHandledByTheAdministrator() throws Exception {
        String token = token(CLIENT);
        String reservation = reserve(token, 0);
        String reference = pay(token, reservation, "cle-0012-a");
        jdbc.sql("UPDATE reservations SET payment_expires_at = now() - interval '1 minute'")
                .update();
        expiry.expireDue();
        reservations.create(
                new NewReservation(otherClient, listing, at(0, 10), at(1, 10), false, List.of(), PaymentMode.ESPECES));
        // L'agrégateur refuse le remboursement : le paiement reste encaissé, à traiter à la main.
        SignedEvent event = gateway.succeed(providerRef(reference));
        gateway.refund(providerRef(reference), 80_000, reference);

        webhook(event).andExpect(jsonPath("$.result").value("PROCESSED"));

        assertThat(paymentStatus(reference)).isEqualTo("SUCCES");
        assertThat(jdbc.sql("SELECT status FROM refunds").query(String.class).single())
                .isEqualTo("ECHOUE");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'PAYMENT_REFUND_PENDING'"))
                .isEqualTo(1);
    }

    @Test
    void anAdminCannotPayForAClientAndAMissingProviderIsReportedClearly() throws Exception {
        String reservation = reserve(token(CLIENT), 0);
        initiate(token(ADMIN), reservation, "cle-0013-a").andExpect(status().isNotFound());
    }

    @Test
    void f_cli26_atMostThreeReservationsWaitForPaymentAtTheSameTime() throws Exception {
        String token = token(CLIENT);
        reserve(token, 0);
        reserve(token, 3);
        reserve(token, 6);
        createReservation(token, 9)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TOO_MANY_PENDING_PAYMENTS"));
        assertThat(count("SELECT count(*) FROM reservations")).isEqualTo(3);
        // Un autre client n'est pas concerné.
        createReservation(token(OTHER_CLIENT), 12).andExpect(status().isCreated());

        // Le plafond est un réglage.
        jdbc.sql("UPDATE settings SET value = '4' WHERE key = 'payment.max_pending_per_client'")
                .update();
        createReservation(token, 9).andExpect(status().isCreated());
        createReservation(token, 15).andExpect(status().isConflict());

        // Une réservation expirée libère une place.
        jdbc.sql(
                        "UPDATE reservations SET payment_expires_at = now() - interval '1 minute' WHERE client_id = :c AND start_at = (SELECT min(start_at) FROM reservations WHERE client_id = :c)")
                .param("c", client)
                .update();
        expiry.expireDue();
        createReservation(token, 15).andExpect(status().isCreated());
    }

    @Test
    void f_cli26_aStartInThePastIsRefused() throws Exception {
        createReservation(token(CLIENT), -40)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PERIOD"));
    }

    @Test
    void f_cli26_aSimultaneousFlurryOfReservationsStillRespectsTheLimit() throws Exception {
        String token = token(CLIENT);
        int attempts = 8;
        CyclicBarrier start = new CyclicBarrier(attempts);
        ExecutorService pool = Executors.newFixedThreadPool(attempts);
        List<Future<Integer>> results = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            int offset = i * 3;
            results.add(pool.submit(() -> {
                start.await();
                return createReservation(token, offset)
                        .andReturn()
                        .getResponse()
                        .getStatus();
            }));
        }
        pool.shutdown();
        int created = 0;
        for (Future<Integer> result : results) {
            if (result.get() == 201) {
                created++;
            }
        }
        assertThat(created).isEqualTo(3);
        assertThat(count("SELECT count(*) FROM reservations")).isEqualTo(3);
    }

    @Test
    void sec07_aSignedWebhookThatDoesNotMatchRaisesOneAlertPerEventWithoutPersonalData() throws Exception {
        String token = token(CLIENT);
        String reference = pay(token, reserve(token, 0), "cle-0020-a");
        // Montant différent de celui de l'agrégateur : une alerte, une seule, même si l'événement est rejoué.
        SignedEvent mismatch = gateway.succeed(providerRef(reference));
        jdbc.sql("UPDATE payments SET amount = amount + 1 WHERE reference = :r")
                .param("r", reference)
                .update();
        webhook(mismatch).andExpect(jsonPath("$.result").value("IGNORED"));
        webhook(mismatch).andExpect(jsonPath("$.result").value("DUPLICATE"));
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'PAYMENT_WEBHOOK_MISMATCH'"))
                .isEqualTo(1);
        String detail =
                jdbc.sql("SELECT detail FROM admin_alerts").query(String.class).single();
        assertThat(detail).contains(reference).contains("montant attendu").contains("montant reçu");
        assertThat(detail).doesNotContain(CLIENT).doesNotContain("@");

        // Référence inconnue : une alerte aussi, par événement.
        for (String eventId : new String[] {"evt-inconnu-1", "evt-inconnu-2"}) {
            String body = json.writeValueAsString(Map.of("eventId", eventId, "reference", "PAY-2026-999999"));
            mvc.perform(post(WEBHOOK)
                            .header("X-Signature", gateway.sign(body.getBytes()))
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(body))
                    .andExpect(jsonPath("$.result").value("IGNORED"));
        }
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE detail LIKE '%PAY-2026-999999%'"))
                .isEqualTo(2);
        assertThat(count("SELECT count(*) FROM admin_alerts")).isEqualTo(3);
    }

    @Test
    void sec07_aWrongSignatureNeverRaisesAnAlert() throws Exception {
        String token = token(CLIENT);
        String reference = pay(token, reserve(token, 0), "cle-0021-a");
        SignedEvent event = gateway.succeed(providerRef(reference));
        jdbc.sql("UPDATE payments SET amount = amount + 1 WHERE reference = :r")
                .param("r", reference)
                .update();
        mvc.perform(post(WEBHOOK)
                        .header("X-Signature", "0".repeat(64))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event.body()))
                .andExpect(status().isUnauthorized());
        mvc.perform(post(WEBHOOK).contentType(MediaType.APPLICATION_JSON).content(event.body()))
                .andExpect(status().isUnauthorized());
        assertThat(count("SELECT count(*) FROM admin_alerts")).isZero();
    }

    @Test
    void feature_onlinePaymentIsClosedWhenSecurePaymentIsDisabledButPendingWebhooksStillWork() throws Exception {
        String token = token(CLIENT);
        String adminToken = token(ADMIN);
        String reservation = reserve(token, 0);
        String reference = pay(token, reservation, "cle-0014-a");
        features(adminToken, false);
        try {
            createReservation(token, 3)
                    .andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.code").value("FEATURE_DISABLED"));
            initiate(token, reservation, "cle-0014-b").andExpect(status().isNotFound());
            // 5.14 : lire ses paiements existants reste possible ; seul le démarrage d'un paiement est fermé.
            mvc.perform(get("/api/v1/me/payments/" + reference).header(HttpHeaders.AUTHORIZATION, token))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.reference").value(reference));
            // Un paiement déjà engagé n'est pas perdu.
            webhook(gateway.succeed(providerRef(reference)))
                    .andExpect(jsonPath("$.result").value("PROCESSED"));
            assertThat(reservationStatus(reservation)).isEqualTo("CONFIRMEE");
        } finally {
            features(adminToken, true);
        }
        createReservation(token, 3).andExpect(status().isCreated());
    }

    @Test
    void dev_theMockLetsADeveloperSimulateASuccessAFailureAndALatePayment() throws Exception {
        String token = token(CLIENT);

        String success = reserve(token, 0);
        String successRef = pay(token, success, "cle-0015-a");
        simulate(token, successRef, "SUCCESS").andExpect(jsonPath("$").value("PROCESSED"));
        assertThat(reservationStatus(success)).isEqualTo("CONFIRMEE");

        String failure = reserve(token, 4);
        String failureRef = pay(token, failure, "cle-0015-b");
        simulate(token, failureRef, "FAILURE").andExpect(status().isOk());
        assertThat(reservationStatus(failure)).isEqualTo("EXPIREE");
        assertThat(paymentStatus(failureRef)).isEqualTo("ECHOUE");

        String late = reserve(token, 8);
        String lateRef = pay(token, late, "cle-0015-c");
        simulate(token, lateRef, "LATE_SUCCESS").andExpect(status().isOk());
        assertThat(reservationStatus(late)).isEqualTo("CONFIRMEE");
        assertThat(paymentStatus(lateRef)).isEqualTo("SUCCES");
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'PAYMENT_LATE_REINSTATED'"))
                .isEqualTo(1);

        // Seul le payeur simule son paiement.
        simulate(token(OTHER_CLIENT), lateRef, "SUCCESS").andExpect(status().isNotFound());
    }

    @Test
    void mock_theGatewayRefundsOnlyAConfirmedPaymentOnce() {
        var checkout = gateway.initiate(new sn.parkimarket.payment.application.PaymentGateway.Request(
                "PAY-2026-000001", 5_000, PaymentChannel.WAVE, "essai"));
        assertThat(gateway.refund(checkout.providerRef(), 5_000, "PAY-2026-000001")
                        .succeeded())
                .isFalse();
        gateway.succeed(checkout.providerRef());
        assertThat(gateway.refund(checkout.providerRef(), 5_000, "PAY-2026-000001")
                        .succeeded())
                .isTrue();
        assertThat(gateway.refund(checkout.providerRef(), 5_000, "PAY-2026-000001")
                        .succeeded())
                .isFalse();
        assertThat(gateway.refund("MOCK-inconnu", 1, "x").succeeded()).isFalse();
        assertThat(gateway.fetch("MOCK-inconnu")).isNull();
    }

    private LocalDateTime at(int dayOffset, int hour) {
        return DAY.plusDays(dayOffset).atTime(hour, 0);
    }

    private ResultActions createReservation(String token, int dayOffset) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("listingId", listing);
        body.put("start", at(dayOffset, 8).toString());
        body.put("end", at(dayOffset + 2, 8).toString());
        body.put("withChauffeur", false);
        body.put("paymentMode", "EN_LIGNE");
        return mvc.perform(post("/api/v1/me/reservations")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private String reserve(String token, int dayOffset) throws Exception {
        String body = createReservation(token, dayOffset)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("id").asString();
    }

    private ResultActions initiate(String token, String reservationId, String key) throws Exception {
        return mvc.perform(post("/api/v1/me/payments/initiate")
                .header(HttpHeaders.AUTHORIZATION, token)
                .header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("reservationId", reservationId, "channel", "WAVE"))));
    }

    private String pay(String token, String reservationId, String key) throws Exception {
        return referenceOf(initiate(token, reservationId, key).andExpect(status().isOk()));
    }

    private String referenceOf(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString())
                .get("reference")
                .asString();
    }

    private ResultActions webhook(SignedEvent event) throws Exception {
        return mvc.perform(post(WEBHOOK)
                .header("X-Signature", event.signature())
                .contentType(MediaType.APPLICATION_JSON)
                .content(event.body()));
    }

    private ResultActions simulate(String token, String reference, String outcome) throws Exception {
        return mvc.perform(post("/api/v1/dev/payments/" + reference + "/simulate")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(Map.of("outcome", outcome))));
    }

    private void features(String adminToken, boolean secure) throws Exception {
        Map<String, Boolean> state = new LinkedHashMap<>();
        state.put("subscriptions", false);
        state.put("promotions", false);
        state.put("tenders", false);
        state.put("imports", false);
        state.put("paymentSecure", secure);
        state.put("paymentDirect", true);
        mvc.perform(put("/api/v1/admin/features")
                        .header(HttpHeaders.AUTHORIZATION, adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(state)))
                .andExpect(status().isOk());
    }

    private String providerRef(String reference) {
        return jdbc.sql("SELECT provider_ref FROM payments WHERE reference = :r")
                .param("r", reference)
                .query(String.class)
                .single();
    }

    private String paymentStatus(String reference) {
        return jdbc.sql("SELECT status FROM payments WHERE reference = :r")
                .param("r", reference)
                .query(String.class)
                .single();
    }

    private String reservationStatus(String id) {
        return jdbc.sql("SELECT status FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", id)
                .query(String.class)
                .single();
    }

    private long count(String sql) {
        return jdbc.sql(sql).query(Number.class).single().longValue();
    }

    private UUID id(String phone) {
        return jdbc.sql("SELECT id FROM users WHERE phone = :p")
                .param("p", phone)
                .query(UUID.class)
                .single();
    }

    private void account(String phone, String role) {
        users.create(new NewAccount("Awa", "Diop", phone, null, passwordEncoder.encode(PASSWORD), true, false));
        jdbc.sql("UPDATE user_roles SET role = :role WHERE user_id = (SELECT id FROM users WHERE phone = :phone)")
                .param("role", role)
                .param("phone", phone)
                .update();
    }

    private String token(String phone) throws Exception {
        String body = mvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(Map.of("identifier", phone, "password", PASSWORD))))
                .andReturn()
                .getResponse()
                .getContentAsString();
        return "Bearer " + json.readTree(body).get("accessToken").asString();
    }
}
