package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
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
import sn.parkimarket.finance.application.CommissionService;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.payment.application.PaymentService;
import sn.parkimarket.payment.infrastructure.MockPaymentGateway;
import sn.parkimarket.rental.application.ReservationExpiryService;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import tools.jackson.databind.json.JsonMapper;

/** 8.4, 8.5, RG-18, F-PRO-31, F-PRO-34 : paiement direct, mode mixte, absences, confirmation du client. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class DirectPaymentIT {

    private static final String CLIENT = "+221775910001";
    private static final String OWNER = "+221775910002";
    private static final String OTHER_OWNER = "+221775910003";
    private static final String ADMIN = "+221775910004";
    private static final String PASSWORD = "Dakar2026";
    private static final LocalDate DAY = LocalDate.now(BusinessTime.ZONE).plusDays(30);

    @Autowired
    sn.parkimarket.rental.application.CashFollowUpService followUp;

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
    private ReservationExpiryService expiry;

    @Autowired
    private PaymentService payments;

    @Autowired
    private CommissionService commissions;

    @Autowired
    private MockPaymentGateway gateway;

    private UUID owner;
    private UUID listing;
    private UUID parking;

    @BeforeEach
    void data() throws Exception {
        reset();
        account(CLIENT, "CLIENT");
        account(OWNER, "OWNER");
        account(OTHER_OWNER, "OWNER");
        account(ADMIN, "ADMIN");
        jdbc.sql("UPDATE users SET birth_date = '1990-01-01', license_date = '2015-01-01'")
                .update();
        owner = id(OWNER);
        SearchData.establishment(jdbc, "Dakar", "parc-direct", true);
        // Location à 25 000 FCFA par jour, commission de 10 % (section 16.4).
        SearchData.listing(
                jdbc,
                "parc-direct",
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
    void reset() throws Exception {
        for (String table : new String[] {
            "commissions",
            "admin_alerts",
            "refunds",
            "payments",
            "payment_webhook_events",
            "reservations",
            "notifications",
            "rental_policies"
        }) {
            jdbc.sql("DELETE FROM " + table).update();
        }
        if (jdbc.sql("SELECT count(*) FROM users WHERE phone = :p")
                        .param("p", ADMIN)
                        .query(Long.class)
                        .single()
                > 0) {
            features(true, true);
        }
        SearchData.clear(jdbc);
    }

    @Test
    void s16_4_aRentalPaidInCashCreatesTheCommissionDueByTheOwner() throws Exception {
        String reservation = reserve("ESPECES", 0);
        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");
        assertThat(count("SELECT total_amount FROM reservations")).isEqualTo(75_000);
        assertThat(count("SELECT online_amount FROM reservations")).isZero();
        assertThat(jdbc.sql("SELECT status FROM payments").query(String.class).single())
                .isEqualTo("EN_ATTENTE_ESPECES");
        assertThat(count("SELECT amount FROM payments")).isEqualTo(75_000);
        assertThat(count("SELECT commission_rate_bp FROM reservations")).isEqualTo(1000);

        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());

        assertThat(jdbc.sql("SELECT status FROM payments").query(String.class).single())
                .isEqualTo("ENCAISSE");
        assertThat(count("SELECT received_amount FROM payments")).isEqualTo(75_000);
        assertThat(jdbc.sql("SELECT direction || ' ' || amount FROM commissions")
                        .query(String.class)
                        .single())
                .isEqualTo("DUE_PAR_PROPRIETAIRE 7500");
        assertThat(commissions.dueByOwner(owner).due()).isEqualTo(7_500);
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'CASH_CONFIRMATION_REQUESTED'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'COMMISSION_DUE'"))
                .isEqualTo(1);
        // Une fois encaissé, plus rien à encaisser.
        cash(token(OWNER), reservation, 75_000)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("NOTHING_TO_COLLECT"));
    }

    @Test
    void r8_4_theCommissionFollowsTheAmountActuallyReceivedAtTheFrozenRate() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 70_000).andExpect(status().isOk());
        // Prix négocié de 70 000 FCFA, au taux de 10 % figé à la réservation.
        assertThat(count("SELECT amount FROM commissions")).isEqualTo(7_000);
        assertThat(count("SELECT base_amount FROM commissions")).isEqualTo(70_000);
        assertThat(count("SELECT rate_bp FROM commissions")).isEqualTo(1000);
    }

    @Test
    void feature_theChoiceOfModeDependsOnTheModulesNotTheReservation() throws Exception {
        String client = token(CLIENT);
        features(false, true);
        book(client, "EN_LIGNE", 0, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FEATURE_DISABLED"));
        book(client, "MIXTE", 0, null).andExpect(status().isNotFound());
        book(client, "ESPECES", 0, null).andExpect(status().isCreated());
        // Sans mode, le premier ouvert est proposé.
        book(client, null, 5, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentMode").value("ESPECES"));

        features(true, false);
        book(client, "ESPECES", 10, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FEATURE_DISABLED"));
        book(client, "MIXTE", 10, null).andExpect(status().isNotFound());
        book(client, null, 10, null)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.paymentMode").value("EN_LIGNE"));
        String reference = jdbc.sql("SELECT reference FROM payments WHERE mode = 'ESPECES' LIMIT 1")
                .query(String.class)
                .single();
        // 5.14 : répondre « Avez-vous bien payé ? » n'est plus fermé ; ici le paiement n'est pas encore encaissé.
        confirm(client, reference, true).andExpect(status().isConflict());
    }

    @Test
    void feature_theClientCanStillAnswerForACashPaymentAlreadyRecordedWhenDirectPaymentIsDisabled() throws Exception {
        String client = token(CLIENT);
        String reservation =
                book(client, "ESPECES", 0, null).andReturn().getResponse().getContentAsString();
        String id = json.readTree(reservation).get("id").asText();
        String reference = jdbc.sql("SELECT reference FROM payments WHERE mode = 'ESPECES' LIMIT 1")
                .query(String.class)
                .single();
        cash(token(OWNER), id, 75_000).andExpect(status().isOk());
        features(true, false);
        try {
            confirm(client, reference, true).andExpect(status().isOk());
            // Un autre client n'y a pas accès.
            confirm(token(OTHER_OWNER), reference, true).andExpect(status().isNotFound());
        } finally {
            features(true, true);
        }
    }

    @Test
    void f_pro02_directPaymentIsOfferedOnlyWhenTheEstablishmentAcceptsIt() throws Exception {
        jdbc.sql("UPDATE parkings SET accepts_cash = false").update();
        String client = token(CLIENT);
        book(client, "ESPECES", 0, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CASH_NOT_ACCEPTED"));
        book(client, "MIXTE", 0, null).andExpect(status().isConflict());
        book(client, "EN_LIGNE", 0, null).andExpect(status().isCreated());
    }

    @Test
    void f_pro31_aManualConfirmationIsAcceptedOrRefusedByTheEstablishment() throws Exception {
        manualConfirmation();
        String accepted = reserve("ESPECES", 0);
        assertThat(statusOf(accepted)).isEqualTo("EN_ATTENTE_CONFIRMATION");
        // Réponse sous 24 h (réglage), ou avant le début si plus tôt (RG-18).
        assertThat(count(
                        "SELECT cast(extract(epoch FROM confirmation_deadline - created_at) AS bigint) FROM reservations WHERE id = CAST('"
                                + accepted + "' AS uuid)"))
                .isBetween(24 * 3600 - 5L, 24 * 3600 + 5L);
        decide(token(OWNER), accepted, "accept")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CONFIRMEE"));
        for (UUID recipient : java.util.List.of(id(CLIENT), owner)) {
            assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RESERVATION_ACCEPTED' AND user_id = '"
                            + recipient + "'"))
                    .isEqualTo(1);
        }
        decide(token(OWNER), accepted, "accept").andExpect(status().isConflict());

        String refused = reserve("ESPECES", 10);
        decide(token(OWNER), refused, "refuse")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REFUSEE"));
        assertThat(jdbc.sql("SELECT status FROM payments WHERE transaction_id = CAST(:id AS uuid)")
                        .param("id", refused)
                        .query(String.class)
                        .single())
                .isEqualTo("ANNULE");
        // Les dates sont libres de nouveau.
        reserve("ESPECES", 10);
    }

    @Test
    void sec_onlyTheOwnerOfTheEstablishmentAnswersItsReservations() throws Exception {
        manualConfirmation();
        String reservation = reserve("ESPECES", 0);
        decide(token(OTHER_OWNER), reservation, "accept").andExpect(status().isNotFound());
        decide(token(CLIENT), reservation, "accept").andExpect(status().isForbidden());
        cash(token(OTHER_OWNER), reservation, 75_000).andExpect(status().isNotFound());
        decide(token(OWNER), UUID.randomUUID().toString(), "accept").andExpect(status().isNotFound());
        assertThat(statusOf(reservation)).isEqualTo("EN_ATTENTE_CONFIRMATION");
    }

    @Test
    void rg18_withoutAnAnswerWithin24HoursTheReservationExpiresAndTheDepositIsRefunded() throws Exception {
        policy(false, 30);
        // Mode mixte : acompte payé en ligne, puis l'établissement ne répond pas.
        String reservation = reserve("MIXTE", 0);
        String reference = pay(token(CLIENT), reservation, "cle-direct-001");
        webhook(gateway.succeed(providerRef(reference)));
        assertThat(statusOf(reservation)).isEqualTo("EN_ATTENTE_CONFIRMATION");
        assertThat(count("SELECT count(*) FROM reservations WHERE confirmation_deadline IS NOT NULL"))
                .isEqualTo(1);
        assertThat(expiry.expireUnanswered()).isZero();

        jdbc.sql("UPDATE reservations SET confirmation_deadline = now() - interval '1 minute'")
                .update();
        assertThat(expiry.expireUnanswered()).isEqualTo(1);
        assertThat(expiry.expireUnanswered()).isZero();

        assertThat(statusOf(reservation)).isEqualTo("EXPIREE");
        assertThat(jdbc.sql("SELECT status FROM payments WHERE reference = :r")
                        .param("r", reference)
                        .query(String.class)
                        .single())
                .isEqualTo("REMBOURSE");
        assertThat(jdbc.sql("SELECT status FROM refunds").query(String.class).single())
                .isEqualTo("REUSSI");
        assertThat(count("SELECT amount FROM refunds")).isEqualTo(count("SELECT online_amount FROM reservations"));
        assertThat(gateway.refunded(providerRef(reference))).isTrue();
        assertThat(jdbc.sql("SELECT status FROM payments WHERE mode = 'ESPECES'")
                        .query(String.class)
                        .single())
                .isEqualTo("ANNULE");
        for (UUID recipient : java.util.List.of(id(CLIENT), owner)) {
            assertThat(count("SELECT count(*) FROM notifications WHERE type = 'RESERVATION_UNANSWERED' AND user_id = '"
                            + recipient + "'"))
                    .isEqualTo(1);
        }
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'PAYMENT_AUTO_REFUNDED'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
    }

    @Test
    void rg18_theDeadlineNeverGoesBeyondTheStartOfTheRental() throws Exception {
        manualConfirmation();
        jdbc.sql("UPDATE settings SET value = '100000' WHERE key = 'rental.confirmation_hours'")
                .update();
        try {
            String reservation = reserve("ESPECES", 0);
            assertThat(count("SELECT count(*) FROM reservations WHERE confirmation_deadline = start_at AND id = CAST('"
                            + reservation + "' AS uuid)"))
                    .isEqualTo(1);
        } finally {
            jdbc.sql("UPDATE settings SET value = '24' WHERE key = 'rental.confirmation_hours'")
                    .update();
        }
    }

    @Test
    void f_cli22_inMixedModeTheDepositIsPaidOnlineAndTheBalanceDirectly() throws Exception {
        // 5 % de 75 000 = 3 750 d'acompte ; commission de 7 500 : 3 750 retenus sur l'acompte, 3 750 dus.
        policy(null, 5);
        String reservation = reserve("MIXTE", 0);
        long fee = count("SELECT service_fee FROM reservations");
        assertThat(statusOf(reservation)).isEqualTo("EN_ATTENTE_PAIEMENT");
        assertThat(count("SELECT online_amount FROM reservations")).isEqualTo(3_750 + fee);
        assertThat(jdbc.sql("SELECT purpose || ' ' || amount FROM payments WHERE mode = 'ESPECES'")
                        .query(String.class)
                        .single())
                .isEqualTo("SOLDE 71250");
        // Rien à encaisser tant que l'acompte n'est pas payé.
        cash(token(OWNER), reservation, 71_250)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RESERVATION_NOT_COLLECTABLE"));

        String reference = pay(token(CLIENT), reservation, "cle-direct-002");
        assertThat(count("SELECT amount FROM payments WHERE reference = '" + reference + "'"))
                .isEqualTo(3_750 + fee);
        assertThat(jdbc.sql("SELECT purpose FROM payments WHERE reference = :r")
                        .param("r", reference)
                        .query(String.class)
                        .single())
                .isEqualTo("ACOMPTE");
        webhook(gateway.succeed(providerRef(reference)));
        assertThat(statusOf(reservation)).isEqualTo("CONFIRMEE");

        cash(token(OWNER), reservation, 71_250).andExpect(status().isOk());
        assertThat(count("SELECT base_amount FROM commissions")).isEqualTo(75_000);
        assertThat(count("SELECT amount FROM commissions")).isEqualTo(3_750);
    }

    @Test
    void f_cli22_aLargeDepositCoversTheWholeCommissionSoNothingIsDue() throws Exception {
        policy(null, 40);
        String reservation = reserve("MIXTE", 0);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-direct-003"))));
        cash(token(OWNER), reservation, 45_000).andExpect(status().isOk());
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(commissions.dueByOwner(owner).due()).isZero();
    }

    @Test
    void r8_4_aClientNotShowingUpIsMarkedAbsentAfterTheToleranceWithoutCommission() throws Exception {
        String reservation = reserve("ESPECES", 0);
        decide(token(OWNER), reservation, "no-show")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("TOO_EARLY"));

        // Début il y a 3 h : le délai de 2 h (réglage) est passé.
        jdbc.sql("UPDATE reservations SET start_at = now() - interval '3 hours', end_at = now() + interval '2 days',"
                        + " no_show_at = now() - interval '1 hour'")
                .update();
        decide(token(OWNER), reservation, "no-show")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("NON_PRESENTE"));
        assertThat(jdbc.sql("SELECT status FROM payments").query(String.class).single())
                .isEqualTo("ANNULE");
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
        assertThat(count("SELECT no_show_count FROM users WHERE phone = '" + CLIENT + "'"))
                .isEqualTo(1);
        // Le calendrier est libéré (RG-11).
        assertThat(count("SELECT count(*) FROM reservations WHERE status IN ('CONFIRMEE','EN_COURS')"))
                .isZero();
    }

    @Test
    void r8_4_afterTwoAbsencesDirectPaymentNeedsADeposit() throws Exception {
        String client = token(CLIENT);
        jdbc.sql("UPDATE users SET no_show_count = 2 WHERE phone = '" + CLIENT + "'")
                .update();

        book(client, "ESPECES", 0, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEPOSIT_REQUIRED"));
        // Mode mixte : l'acompte est le minimum pour un client absent deux fois (30 %), non choisi par le client.
        policy(null, null);
        book(client, "MIXTE", 0, null).andExpect(status().isCreated());
        long base = count("SELECT total_amount - service_fee FROM reservations");
        assertThat(count("SELECT online_amount - service_fee FROM reservations"))
                .isEqualTo(base * 30 / 100);
        // Moins d'absences que la limite : le paiement direct est de nouveau libre.
        jdbc.sql("UPDATE users SET no_show_count = 1 WHERE phone = '" + CLIENT + "'")
                .update();
        book(client, "ESPECES", 10, null).andExpect(status().isCreated());
    }

    @Test
    void f_pro05_anEstablishmentCanRequireADepositForDirectPayments() throws Exception {
        String ownerToken = token(OWNER);
        mvc.perform(put("/api/v1/owner/parkings/" + parking + "/rental-policy")
                        .header(HttpHeaders.AUTHORIZATION, ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"directDepositPercent\":60}"))
                .andExpect(status().isBadRequest());
        String client = token(CLIENT);
        // Sans acompte exigé, le mode mixte n'est pas proposé.
        book(client, "MIXTE", 0, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MIXED_NOT_AVAILABLE"));

        policy(null, 20);
        book(client, "ESPECES", 0, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DEPOSIT_REQUIRED"));
        book(client, "MIXTE", 0, null).andExpect(status().isCreated());
        long base = count("SELECT total_amount - service_fee FROM reservations");
        assertThat(count("SELECT online_amount - service_fee FROM reservations"))
                .isEqualTo(base * 20 / 100);
    }

    @Test
    void r8_4_aNoFromTheClientRaisesAnAlertAndBlocksTheCommission() throws Exception {
        String client = token(CLIENT);
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        String reference =
                jdbc.sql("SELECT reference FROM payments").query(String.class).single();

        confirm(token(OTHER_OWNER), reference, false).andExpect(status().isNotFound());
        confirm(client, reference, false).andExpect(status().isOk());

        assertThat(jdbc.sql("SELECT client_confirmed FROM payments")
                        .query(Boolean.class)
                        .single())
                .isFalse();
        assertThat(jdbc.sql("SELECT blocked_at IS NOT NULL FROM commissions")
                        .query(Boolean.class)
                        .single())
                .isTrue();
        assertThat(commissions.dueByOwner(owner).due()).isZero();
        assertThat(commissions.dueByOwner(owner).blocked()).isEqualTo(7_500);
        mvc.perform(get("/api/v1/admin/alerts").header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].type").value("CASH_PAYMENT_DISPUTED"))
                .andExpect(jsonPath("$.content[0].parkingId").value(parking.toString()));
        mvc.perform(get("/api/v1/admin/alerts").header(HttpHeaders.AUTHORIZATION, client))
                .andExpect(status().isForbidden());
        // Une seule réponse.
        confirm(client, reference, true).andExpect(status().isConflict());
        assertThat(count("SELECT count(*) FROM admin_alerts")).isEqualTo(1);
    }

    @Test
    void r8_4_theQuestionIsOnTheReservationFromTheCollectionUntilTheClientAnswers() throws Exception {
        String client = token(CLIENT);
        String reservation = reserve("ESPECES", 0);
        String path = "/api/v1/me/reservations/" + reservation;
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, client))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cashConfirmation").doesNotExist());

        cash(token(OWNER), reservation, 70_000).andExpect(status().isOk());
        String reference =
                jdbc.sql("SELECT reference FROM payments").query(String.class).single();
        // Le montant demandé est celui que l'établissement déclare avoir reçu, pas le total.
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, client))
                .andExpect(jsonPath("$.cashConfirmation.reference").value(reference))
                .andExpect(jsonPath("$.cashConfirmation.amount").value(70_000));
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER)))
                .andExpect(status().isNotFound());

        confirm(client, reference, true).andExpect(status().isOk());
        mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, client))
                .andExpect(jsonPath("$.cashConfirmation").doesNotExist());
    }

    @Test
    void r8_4_aYesFromTheClientConfirmsWithoutAnyAlert() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        String reference =
                jdbc.sql("SELECT reference FROM payments").query(String.class).single();
        confirm(token(CLIENT), reference, true).andExpect(status().isOk());
        assertThat(jdbc.sql("SELECT client_confirmed FROM payments")
                        .query(Boolean.class)
                        .single())
                .isTrue();
        assertThat(count("SELECT count(*) FROM admin_alerts")).isZero();
        assertThat(commissions.dueByOwner(owner).due()).isEqualTo(7_500);
        // Rien à confirmer avant l'encaissement.
        reserve("ESPECES", 10);
        String pending = jdbc.sql("SELECT reference FROM payments WHERE status = 'EN_ATTENTE_ESPECES'")
                .query(String.class)
                .single();
        confirm(token(CLIENT), pending, true).andExpect(status().isConflict());
    }

    @Test
    void r8_4_withoutAnAnswerFrom72HoursThePaymentIsConsideredConfirmed() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        assertThat(followUp.confirmSilentClients()).isZero();

        jdbc.sql("UPDATE reservations SET client_confirmation_deadline = now() + interval '1 hour'")
                .update();
        assertThat(followUp.confirmSilentClients()).isZero();
        jdbc.sql("UPDATE reservations SET client_confirmation_deadline = now() - interval '1 hour'")
                .update();
        assertThat(followUp.confirmSilentClients()).isEqualTo(1);
        assertThat(followUp.confirmSilentClients()).isZero();

        assertThat(jdbc.sql("SELECT client_confirmed AND client_confirmed_automatically FROM payments")
                        .query(Boolean.class)
                        .single())
                .isTrue();
        assertThat(count("SELECT count(*) FROM admin_alerts")).isZero();
    }

    @Test
    void r8_4_aContestedPaymentIsNeverConfirmedAutomatically() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());
        confirm(
                        token(CLIENT),
                        jdbc.sql("SELECT reference FROM payments")
                                .query(String.class)
                                .single(),
                        false)
                .andExpect(status().isOk());
        jdbc.sql("UPDATE reservations SET client_confirmation_deadline = now() - interval '28 hours'")
                .update();
        assertThat(followUp.confirmSilentClients()).isZero();
        assertThat(jdbc.sql("SELECT client_confirmed FROM payments")
                        .query(Boolean.class)
                        .single())
                .isFalse();
    }

    // ----- aides -----

    private ResultActions book(String token, String mode, int dayOffset, Integer depositPercent) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("listingId", listing);
        body.put("start", DAY.plusDays(dayOffset).atTime(8, 0).toString());
        body.put("end", DAY.plusDays(dayOffset + 3).atTime(8, 0).toString());
        body.put("withChauffeur", false);
        if (mode != null) {
            body.put("paymentMode", mode);
        }
        if (depositPercent != null) {
            body.put("depositPercent", depositPercent);
        }
        return mvc.perform(post("/api/v1/me/reservations")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json.writeValueAsString(body)));
    }

    private String reserve(String mode, int dayOffset) throws Exception {
        return reserve(mode, dayOffset, null);
    }

    private String reserve(String mode, int dayOffset, Integer depositPercent) throws Exception {
        String body = book(token(CLIENT), mode, dayOffset, depositPercent)
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("id").asString();
    }

    private ResultActions cash(String ownerToken, String reservationId, long amount) throws Exception {
        return mvc.perform(post("/api/v1/owner/reservations/" + reservationId + "/cash-received")
                .header(HttpHeaders.AUTHORIZATION, ownerToken)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":" + amount + "}"));
    }

    private ResultActions decide(String ownerToken, String reservationId, String action) throws Exception {
        return mvc.perform(post("/api/v1/owner/reservations/" + reservationId + "/" + action)
                .header(HttpHeaders.AUTHORIZATION, ownerToken));
    }

    private ResultActions confirm(String token, String reference, boolean paid) throws Exception {
        return mvc.perform(post("/api/v1/me/payments/" + reference + "/cash-confirmation")
                .header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"paid\":" + paid + "}"));
    }

    private String pay(String token, String reservationId, String key) throws Exception {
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

    private void webhook(MockPaymentGateway.SignedEvent event) throws Exception {
        mvc.perform(post("/api/v1/webhooks/payments/mock")
                        .header("X-Signature", event.signature())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(event.body()))
                .andExpect(status().isOk());
    }

    private String providerRef(String reference) {
        return jdbc.sql("SELECT provider_ref FROM payments WHERE reference = :r")
                .param("r", reference)
                .query(String.class)
                .single();
    }

    /** Confirmation manuelle : l'établissement répond à chaque réservation (F-PRO-05). */
    private void manualConfirmation() throws Exception {
        policy(false, null);
    }

    /** Politique de l'établissement : confirmation manuelle ou non, acompte exigé pour le paiement direct. */
    private void policy(Boolean autoConfirm, Integer deposit) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("autoConfirm", autoConfirm);
        body.put("directDepositPercent", deposit);
        mvc.perform(put("/api/v1/owner/parkings/" + parking + "/rental-policy")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isOk());
    }

    private void features(boolean secure, boolean direct) throws Exception {
        Map<String, Boolean> state = new LinkedHashMap<>();
        state.put("subscriptions", false);
        state.put("promotions", false);
        state.put("tenders", false);
        state.put("imports", false);
        state.put("paymentSecure", secure);
        state.put("paymentDirect", direct);
        mvc.perform(put("/api/v1/admin/features")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(state)))
                .andExpect(status().isOk());
    }

    private String statusOf(String reservationId) {
        return jdbc.sql("SELECT status FROM reservations WHERE id = CAST(:id AS uuid)")
                .param("id", reservationId)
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
