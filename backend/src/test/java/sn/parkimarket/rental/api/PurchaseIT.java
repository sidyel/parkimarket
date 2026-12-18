package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.sale.application.PurchaseService;
import tools.jackson.databind.JsonNode;

/**
 * F-CLI-33 à F-CLI-35, F-PRO-41, F-PRO-42, RG-30 à RG-33, 8.3 : blocage, désistement, conclusion, remise et fonds, avec
 * les deux ventes de référence (8 000 000 FCFA avec 500 000 FCFA d'acompte, puis 20 000 000 FCFA en direct).
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class PurchaseIT extends SaleSupport {

    @Autowired
    PurchaseService purchases;

    @BeforeEach
    void commissionRate() {
        // Les taux viennent de la base : la vente de référence suppose 3 % plafonnés à 500 000 FCFA (RG-33).
        assertThat(count("SELECT count(*) FROM commission_rates WHERE transaction_type = 'VENTE'"))
                .isPositive();
    }

    String block(String token, boolean terms, int expected) throws Exception {
        JsonNode body =
                send("/api/v1/me/purchases", token, Map.of("listingId", sale, "termsAccepted", terms), expected);
        return expected == 201 ? body.get("id").asString() : body.path("code").asString();
    }

    /** Bloque le véhicule et paie l'acompte en ligne. */
    String blockedWithDeposit() throws Exception {
        String id = block(token(CLIENT), true, 201);
        String reference = payPurchase(token(CLIENT), id, "cle-achat-" + id);
        webhook(gateway.succeed(providerRef(reference)));
        assertThat(statusOfHold(id)).isEqualTo("BLOQUEE");
        return id;
    }

    String payPurchase(String token, String id, String key) throws Exception {
        String body = mvc.perform(post("/api/v1/me/payments/initiate")
                        .header(HttpHeaders.AUTHORIZATION, token)
                        .header("Idempotency-Key", key)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                Map.of("reservationId", id, "channel", "WAVE", "transactionType", "VENTE"))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("reference").asString();
    }

    String statusOfHold(String id) {
        return jdbc.sql("SELECT status FROM purchase_holds WHERE id = CAST(:id AS uuid)")
                .param("id", id)
                .query(String.class)
                .single();
    }

    JsonNode conclude(String id, Long price, boolean online, boolean cancelRentals, int expected) throws Exception {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("finalPrice", price);
        body.put("online", online);
        body.put("cancelRentals", cancelRentals);
        return send(staff("/purchases/" + id + "/conclude"), token(OWNER), body, expected);
    }

    long payouts(String id) {
        return count("SELECT coalesce(sum(amount), 0) FROM payouts WHERE transaction_id = CAST('" + id + "' AS uuid)");
    }

    long retained(String id) {
        return count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'RETENUE'"
                + " AND transaction_id = CAST('" + id + "' AS uuid)");
    }

    long due(String id) {
        return count("SELECT coalesce(sum(amount), 0) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"
                + " AND transaction_id = CAST('" + id + "' AS uuid)");
    }

    // ----- blocage (F-CLI-33, RG-30) -----

    @Test
    void fCli33_theDepositIsPaidOnlineThenTheVehicleIsBlockedAndContactsOpen() throws Exception {
        String id = block(token(CLIENT), true, 201);
        assertThat(statusOfHold(id)).isEqualTo("ACOMPTE_EN_ATTENTE");
        String conversation = send("/api/v1/me/conversations", token(CLIENT), Map.of("listingId", sale), 200)
                .get("id")
                .asString();
        assertThat(getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                        .get("contactsHidden")
                        .asBoolean())
                .isTrue();
        // MKT-14, option C : pas de lien WhatsApp tant que les coordonnées sont masquées.
        assertThat(getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                                .path("whatsappUrl")
                                .isMissingNode()
                        || getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                                .get("whatsappUrl")
                                .isNull())
                .isTrue();

        webhook(gateway.succeed(providerRef(payPurchase(token(CLIENT), id, "cle-bloc-1"))));

        JsonNode mine = getJson("/api/v1/me/purchases/" + id, token(CLIENT));
        assertThat(mine.get("status").asString()).isEqualTo("BLOQUEE");
        assertThat(mine.get("fundsState").asString()).isEqualTo("BLOQUES");
        assertThat(mine.get("expiresAt").asString()).isNotBlank();
        assertThat(getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                        .get("contactsHidden")
                        .asBoolean())
                .isFalse();
        // MKT-14 : le lien wa.me vers le numéro professionnel apparaît une fois les coordonnées débloquées.
        String whatsapp = getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                .get("whatsappUrl")
                .asString();
        assertThat(whatsapp).startsWith("https://wa.me/").contains("?text=");
    }

    @Test
    void rg30_aSecondClientCannotBlockTheSameVehicle() throws Exception {
        blockedWithDeposit();
        assertThat(block(token(OTHER_OWNER), true, 409)).isEqualTo("VEHICLE_ALREADY_HELD");
    }

    @Test
    void rg30_theConditionsMustBeAcceptedWhenThereIsADeposit() throws Exception {
        assertThat(block(token(CLIENT), false, 400)).isEqualTo("PURCHASE_TERMS_REQUIRED");
    }

    @Test
    void rg30_theHoldEndsWithoutSaleAndTheDepositIsRefunded() throws Exception {
        String id = blockedWithDeposit();
        jdbc.sql("UPDATE purchase_holds SET expires_at = now() - interval '1 minute'")
                .update();
        assertThat(purchases.expireDue()).isEqualTo(1);
        assertThat(statusOfHold(id)).isEqualTo("EXPIREE");
        assertThat(getJson("/api/v1/me/purchases/" + id, token(CLIENT))
                        .get("fundsState")
                        .asString())
                .isEqualTo("REMBOURSES");
        // Le véhicule est libre : un autre client peut le bloquer.
        assertThat(block(token(OTHER_OWNER), true, 201)).isNotBlank();
    }

    @Test
    void s13_2_aHoldExpiringWithinTheReminderDelayIsAnnouncedOnlyOnce() throws Exception {
        blockedWithDeposit();
        assertThat(purchases.remind()).isZero();
        jdbc.sql("UPDATE purchase_holds SET expires_at = now() + interval '6 hours'")
                .update();
        assertThat(purchases.remind()).isEqualTo(1);
        assertThat(purchases.remind()).isZero();
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'SALE_HOLD_REMINDER'"))
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    void rg30_anUnpaidDepositFreesTheVehicle() throws Exception {
        String id = block(token(CLIENT), true, 201);
        jdbc.sql("UPDATE purchase_holds SET payment_expires_at = now() - interval '1 minute'")
                .update();
        assertThat(purchases.expirePayments()).isEqualTo(1);
        assertThat(statusOfHold(id)).isEqualTo("EXPIREE");
        assertThat(block(token(OTHER_OWNER), true, 201)).isNotBlank();
    }

    @Test
    void rg30_aDepositPaidAfterTheDelayReinstatesTheHoldWhenNobodyElseBlockedTheVehicle() throws Exception {
        String id = block(token(CLIENT), true, 201);
        String reference = payPurchase(token(CLIENT), id, "cle-tardive-1");
        jdbc.sql("UPDATE purchase_holds SET payment_expires_at = now() - interval '1 minute'")
                .update();
        assertThat(purchases.expirePayments()).isEqualTo(1);
        assertThat(statusOfHold(id)).isEqualTo("EXPIREE");

        webhook(gateway.succeed(providerRef(reference)));

        assertThat(statusOfHold(id)).isEqualTo("BLOQUEE");
        assertThat(getJson("/api/v1/me/purchases/" + id, token(CLIENT))
                        .get("fundsState")
                        .asString())
                .isEqualTo("BLOQUES");
        // Le véhicule est de nouveau bloqué : un autre client ne peut pas le prendre.
        block(token(OTHER_OWNER), true, 409);
    }

    @Test
    void rg30_aDepositPaidAfterTheDelayIsRefundedWhenAnotherClientBlockedTheVehicle() throws Exception {
        String id = block(token(CLIENT), true, 201);
        String reference = payPurchase(token(CLIENT), id, "cle-tardive-2");
        jdbc.sql("UPDATE purchase_holds SET payment_expires_at = now() - interval '1 minute'")
                .update();
        assertThat(purchases.expirePayments()).isEqualTo(1);
        String other = block(token(OTHER_OWNER), true, 201);

        webhook(gateway.succeed(providerRef(reference)));

        assertThat(statusOfHold(id)).isEqualTo("EXPIREE");
        assertThat(statusOfHold(other)).isEqualTo("ACOMPTE_EN_ATTENTE");
        assertThat(count("SELECT count(*) FROM refunds WHERE reason LIKE 'Paiement reçu après l%expiration%'"))
                .isEqualTo(1);
    }

    @Test
    void f_pro_theHoldDurationIsTheEstablishmentsOtherwiseThePlatforms() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(staff("/purchase-hold"))
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"hours\":24}"))
                .andExpect(status().isOk());
        String id = blockedWithDeposit();
        long hours = count("SELECT round(extract(epoch FROM (expires_at - blocked_at)) / 3600) FROM purchase_holds"
                + " WHERE id = CAST('" + id + "' AS uuid)");
        assertThat(hours).isEqualTo(24);
    }

    // ----- désistement (RG-31) -----

    @Test
    void rg31_whenTheClientDesistsTheDepositStaysWithTheEstablishmentMinusTheSaleCommission() throws Exception {
        String id = blockedWithDeposit();
        send("/api/v1/me/purchases/" + id + "/desist", token(CLIENT), null, 200);
        assertThat(statusOfHold(id)).isEqualTo("ANNULEE");
        // 3 % de l'acompte conservé : 15 000 FCFA pour la plateforme, 485 000 FCFA à reverser.
        assertThat(retained(id)).isEqualTo(15_000);
        assertThat(payouts(id)).isEqualTo(485_000);
    }

    @Test
    void rg31_theClientCanContestADesistDeclaredByTheEstablishmentAndTheAdminIsAlerted() throws Exception {
        String id = blockedWithDeposit();
        send(staff("/purchases/" + id + "/desist"), token(OWNER), Map.of("reason", "Client absent"), 200);
        assertThat(payouts(id)).isZero();
        send("/api/v1/me/purchases/" + id + "/contest-desist", token(CLIENT), null, 200);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'PURCHASE_DESIST_CONTESTED'"))
                .isEqualTo(1);
        jdbc.sql("UPDATE purchase_holds SET contest_until = now() - interval '1 minute'")
                .update();
        assertThat(purchases.settleDesists()).isZero();
        assertThat(payouts(id)).isZero();
    }

    @Test
    void rg31_withoutContestTheDepositIsKeptAfterTheDelay() throws Exception {
        String id = blockedWithDeposit();
        send(staff("/purchases/" + id + "/desist"), token(OWNER), Map.of("reason", "Client absent"), 200);
        jdbc.sql("UPDATE purchase_holds SET contest_until = now() - interval '1 minute'")
                .update();
        assertThat(purchases.settleDesists()).isEqualTo(1);
        assertThat(payouts(id)).isEqualTo(485_000);
        assertThat(retained(id)).isEqualTo(15_000);
    }

    // ----- vente de référence (a) : 8 000 000 FCFA, acompte de 500 000 en ligne, solde direct -----

    @Test
    void referenceSaleA_commissionIsRetainedOnTheDepositAndTheRestIsReversed() throws Exception {
        String id = blockedWithDeposit();
        JsonNode concluded = conclude(id, null, false, false, 200);
        assertThat(concluded.get("finalPrice").asLong()).isEqualTo(PRICE);
        assertThat(concluded.get("balanceMode").asString()).isEqualTo("DIRECT");
        assertThat(concluded.get("balanceAmount").asLong()).isEqualTo(7_500_000);
        // RG-32 : le véhicule est vendu, l'annonce est fermée.
        assertThat(count("SELECT count(*) FROM vehicles WHERE status = 'VENDU'"))
                .isEqualTo(1);
        assertThat(count("SELECT count(*) FROM listings WHERE type = 'VENTE' AND status = 'ARCHIVEE'"))
                .isEqualTo(1);

        send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 409); // solde non réglé
        send(staff("/purchases/" + id + "/cash-received"), token(OWNER), null, 200);
        // 8.3 : 240 000 FCFA retenus sur l'acompte, rien à régler en plus.
        assertThat(due(id)).isZero();
        assertThat(payouts(id)).isZero(); // les fonds restent bloqués jusqu'à la remise

        send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 200);
        send("/api/v1/me/purchases/" + id + "/keys", token(CLIENT), null, 200);

        assertThat(retained(id)).isEqualTo(240_000);
        assertThat(payouts(id)).isEqualTo(260_000);
        assertThat(getJson("/api/v1/me/purchases/" + id, token(CLIENT))
                        .get("fundsState")
                        .asString())
                .isEqualTo("LIBERES");
    }

    // ----- vente de référence (b) : 20 000 000 FCFA en direct, commission plafonnée -----

    @Test
    void referenceSaleB_theCommissionIsCappedAtFiveHundredThousand() throws Exception {
        jdbc.sql("UPDATE sale_terms SET price = 20000000, deposit_amount = NULL")
                .update();
        String id = block(token(CLIENT), false, 201);
        assertThat(statusOfHold(id)).isEqualTo("BLOQUEE");

        conclude(id, null, false, false, 200);
        send(staff("/purchases/" + id + "/cash-received"), token(OWNER), null, 200);

        assertThat(due(id)).isEqualTo(500_000);
        send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 200);
        send("/api/v1/me/purchases/" + id + "/keys", token(CLIENT), null, 200);
        assertThat(payouts(id)).isZero(); // rien n'a été payé en ligne
    }

    @Test
    void rg33_theFinalPriceReplacesTheListedPriceForTheCommission() throws Exception {
        jdbc.sql("UPDATE sale_terms SET price = 10000000, deposit_amount = NULL")
                .update();
        String id = block(token(CLIENT), false, 201);
        conclude(id, 7_000_000L, false, false, 200);
        send(staff("/purchases/" + id + "/cash-received"), token(OWNER), null, 200);
        assertThat(due(id)).isEqualTo(210_000);
    }

    // ----- remise, contestation, délai (8.7) -----

    @Test
    void f_cli35_aDisputeBlocksTheFundsAndAlertsTheAdmin() throws Exception {
        String id = blockedWithDeposit();
        conclude(id, null, false, false, 200);
        send(staff("/purchases/" + id + "/cash-received"), token(OWNER), null, 200);
        send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 200);
        send("/api/v1/me/purchases/" + id + "/dispute", token(CLIENT), Map.of("reason", "Pas de clés"), 200);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'PURCHASE_DISPUTED'"))
                .isEqualTo(1);
        jdbc.sql("UPDATE purchase_holds SET release_at = now() - interval '1 minute'")
                .update();
        assertThat(purchases.releaseDue()).isZero();
        assertThat(payouts(id)).isZero();
        send("/api/v1/me/purchases/" + id + "/keys", token(CLIENT), null, 409);
    }

    @Test
    void f_cli35_withoutAnswerTheFundsAreReleasedAfterTheDelay() throws Exception {
        String id = blockedWithDeposit();
        conclude(id, null, false, false, 200);
        send(staff("/purchases/" + id + "/cash-received"), token(OWNER), null, 200);
        send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 200);
        assertThat(purchases.releaseDue()).isZero(); // le délai n'est pas passé
        jdbc.sql("UPDATE purchase_holds SET release_at = now() - interval '1 minute'")
                .update();
        assertThat(purchases.releaseDue()).isEqualTo(1);
        assertThat(payouts(id)).isEqualTo(260_000);
    }

    @Test
    void f_cli35_theBalanceCanBePaidOnline() throws Exception {
        String id = blockedWithDeposit();
        JsonNode concluded = conclude(id, null, true, false, 200);
        assertThat(concluded.get("balanceMode").asString()).isEqualTo("EN_LIGNE");
        send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 409);
        webhook(gateway.succeed(providerRef(payPurchase(token(CLIENT), id, "cle-solde-" + id))));
        send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 200);
        send("/api/v1/me/purchases/" + id + "/keys", token(CLIENT), null, 200);
        // Tout est payé en ligne : 240 000 FCFA retenus, 7 760 000 FCFA à reverser.
        assertThat(retained(id)).isEqualTo(240_000);
        assertThat(payouts(id)).isEqualTo(7_760_000);
    }

    @Test
    void f_cli35_theClientIsAskedWhetherHePaidTheDirectBalance() throws Exception {
        String id = blockedWithDeposit();
        conclude(id, null, false, false, 200);
        send(staff("/purchases/" + id + "/cash-received"), token(OWNER), null, 200);
        JsonNode mine = getJson("/api/v1/me/purchases/" + id, token(CLIENT));
        assertThat(mine.get("cashQuestionAmount").asLong()).isEqualTo(7_500_000);
        send("/api/v1/me/purchases/" + id + "/cash-answer", token(CLIENT), Map.of("paid", false), 200);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'CASH_PAYMENT_DISPUTED'"))
                .isEqualTo(1);
    }

    // ----- cas croisés (RG-32, F-PRO-22) -----

    @Test
    void rg32_upcomingRentalsOfTheVehicleAreCancelledOnlyAfterTheWarning() throws Exception {
        String id = blockedWithDeposit();
        UUID vehicle = jdbc.sql("SELECT vehicle_id FROM listings WHERE id = :id")
                .param("id", sale)
                .query(UUID.class)
                .single();
        String reservation = reserve("EN_LIGNE", 5);
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-loc-" + reservation))));
        jdbc.sql("UPDATE reservations SET vehicle_id = :v WHERE id = CAST(:id AS uuid)")
                .param("v", vehicle)
                .param("id", reservation)
                .update();

        assertThat(getJson(staff("/purchases/" + id + "/upcoming-rentals"), token(OWNER)))
                .hasSize(1);
        assertThat(conclude(id, null, false, false, 409).get("code").asString()).isEqualTo("SALE_UPCOMING_RENTALS");
        conclude(id, null, false, true, 200);
        assertThat(statusOf(reservation)).isEqualTo("ANNULEE_PARKING");
        // Payée en ligne : remboursée à 100 %.
        assertThat(paymentStatus(reservation)).isEqualTo("REMBOURSE");
    }

    @Test
    void fPro22_aRentalInProgressBlocksTheHandover() throws Exception {
        String id = blockedWithDeposit();
        conclude(id, null, false, false, 200);
        send(staff("/purchases/" + id + "/cash-received"), token(OWNER), null, 200);
        UUID vehicle = jdbc.sql("SELECT vehicle_id FROM listings WHERE id = :id")
                .param("id", sale)
                .query(UUID.class)
                .single();
        String reservation = reserve("ESPECES", 2);
        jdbc.sql("UPDATE reservations SET vehicle_id = :v, status = 'EN_COURS' WHERE id = CAST(:id AS uuid)")
                .param("v", vehicle)
                .param("id", reservation)
                .update();
        assertThat(send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 409)
                        .get("code")
                        .asString())
                .isEqualTo("SALE_RENTAL_IN_PROGRESS");
    }

    @Test
    void rg32_soldCanNoLongerBeSetByHand() throws Exception {
        UUID vehicle = jdbc.sql("SELECT vehicle_id FROM listings WHERE id = :id")
                .param("id", sale)
                .query(UUID.class)
                .single();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                                "/api/v1/owner/vehicles/" + vehicle + "/status")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"VENDU\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void f_pro42_aFinalPriceMoreThanTwentyPercentBelowTheListedPriceRaisesAnAlert() throws Exception {
        String exactly = blockedWithDeposit();
        conclude(exactly, 6_400_000L, false, false, 200); // exactement 20 % : pas d'alerte
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'SALE_PRICE_BELOW_LISTING'"))
                .isZero();
    }

    @Test
    void f_pro42_belowTwentyPercentAlerts() throws Exception {
        String id = blockedWithDeposit();
        conclude(id, 6_399_999L, false, false, 200);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'SALE_PRICE_BELOW_LISTING'"))
                .isEqualTo(1);
    }

    @Test
    void anAcceptedOfferSetsTheHoldPrice() throws Exception {
        String offer = offer(7_000_000);
        send(staff("/offers/" + offer + "/accept"), token(OWNER), null, 200);
        String id = block(token(CLIENT), true, 201);
        assertThat(getJson("/api/v1/me/purchases/" + id, token(CLIENT))
                        .get("price")
                        .asLong())
                .isEqualTo(7_000_000);
    }

    @Test
    void anotherEstablishmentCannotActOnThePurchase() throws Exception {
        String id = blockedWithDeposit();
        mvc.perform(post("/api/v1/owner/parkings/" + parking + "/purchases/" + id + "/conclude")
                        .header(HttpHeaders.AUTHORIZATION, token(OTHER_OWNER))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"online\":false,\"cancelRentals\":false}"))
                .andExpect(status().isNotFound());
        send("/api/v1/me/purchases/" + id + "/keys", token(OTHER_OWNER), null, 404);
    }

    // ----- décision de l'administrateur (13.2 « décision rendue ») -----

    String disputedPurchase() throws Exception {
        String id = blockedWithDeposit();
        conclude(id, null, false, false, 200);
        send(staff("/purchases/" + id + "/cash-received"), token(OWNER), null, 200);
        send(staff("/purchases/" + id + "/handover"), token(OWNER), null, 200);
        send("/api/v1/me/purchases/" + id + "/dispute", token(CLIENT), Map.of("reason", "Pas de clés"), 200);
        return id;
    }

    String alert(String type) {
        return jdbc.sql("SELECT id FROM admin_alerts WHERE type = :t AND resolved_at IS NULL")
                .param("t", type)
                .query(String.class)
                .single();
    }

    JsonNode decide(String type, Map<String, Object> body, int expected) throws Exception {
        return send("/api/v1/admin/alerts/" + alert(type) + "/handle", token(ADMIN), body, expected);
    }

    @Test
    void fAdm_aDisputedHandoverCanBeDecidedInFavourOfTheEstablishment() throws Exception {
        String id = disputedPurchase();
        decide("PURCHASE_DISPUTED", Map.of("note", "Clés remises, preuve fournie", "decision", "LIBERER"), 200);

        // Vente de référence : 240 000 FCFA de commission retenue sur l'acompte, 260 000 FCFA reversés.
        assertThat(payouts(id)).isEqualTo(260_000);
        assertThat(getJson("/api/v1/me/purchases/" + id, token(CLIENT))
                        .get("fundsState")
                        .asString())
                .isEqualTo("LIBERES");
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'PURCHASE_DISPUTED' AND resolved_at IS NULL"))
                .isZero();
        assertThat(count("SELECT count(*) FROM audit_logs WHERE action = 'ADMIN_ALERT_HANDLED'"))
                .isEqualTo(1);
        // Les deux parties sont prévenues.
        assertThat(count("SELECT count(*) FROM notifications WHERE type = 'SALE_DECISION'"))
                .isGreaterThanOrEqualTo(2);
    }

    @Test
    void fAdm_aDisputedHandoverCanBePartiallyRefundedTheRestGoesToTheEstablishment() throws Exception {
        String id = disputedPurchase();
        decide(
                "PURCHASE_DISPUTED",
                Map.of("note", "Documents manquants", "decision", "REMBOURSER", "amount", 200_000),
                200);

        assertThat(count("SELECT coalesce(sum(r.amount), 0) FROM refunds r WHERE r.status = 'REUSSI'"))
                .isEqualTo(200_000);
        // 300 000 FCFA restent : 240 000 de commission sont retenus d'abord, 60 000 sont reversés.
        assertThat(payouts(id)).isEqualTo(60_000);
        assertThat(count("SELECT count(*) FROM admin_alerts WHERE type = 'PURCHASE_DISPUTED' AND resolved_at IS NULL"))
                .isZero();
    }

    @Test
    void fAdm_aContestedDesistCanBeRefundedInFull() throws Exception {
        String id = blockedWithDeposit();
        send(staff("/purchases/" + id + "/desist"), token(OWNER), Map.of("reason", "Client absent"), 200);
        send("/api/v1/me/purchases/" + id + "/contest-desist", token(CLIENT), null, 200);

        decide("PURCHASE_DESIST_CONTESTED", Map.of("note", "Le client était présent", "decision", "REMBOURSER"), 200);

        assertThat(count("SELECT coalesce(sum(r.amount), 0) FROM refunds r WHERE r.status = 'REUSSI'"))
                .isEqualTo(500_000);
        assertThat(jdbc.sql("SELECT deposit_outcome FROM purchase_holds")
                        .query(String.class)
                        .single())
                .isEqualTo("REMBOURSE");
        assertThat(payouts(id)).isZero();
    }

    @Test
    void fAdm_aContestedDesistCanBeDecidedInFavourOfTheEstablishment() throws Exception {
        String id = blockedWithDeposit();
        send(staff("/purchases/" + id + "/desist"), token(OWNER), Map.of("reason", "Client absent"), 200);
        send("/api/v1/me/purchases/" + id + "/contest-desist", token(CLIENT), null, 200);

        decide("PURCHASE_DESIST_CONTESTED", Map.of("note", "Absence confirmée", "decision", "LIBERER"), 200);

        assertThat(jdbc.sql("SELECT deposit_outcome FROM purchase_holds")
                        .query(String.class)
                        .single())
                .isEqualTo("CONSERVE");
        assertThat(payouts(id)).isEqualTo(485_000);
    }

    @Test
    void fAdm_theDecisionNeedsAChoiceAReasonAnAmountWithinWhatIsBlockedAndTheAdminRole() throws Exception {
        disputedPurchase();
        String alert = alert("PURCHASE_DISPUTED");
        send("/api/v1/admin/alerts/" + alert + "/handle", token(ADMIN), Map.of("note", "x"), 400);
        send("/api/v1/admin/alerts/" + alert + "/handle", token(ADMIN), Map.of("decision", "LIBERER"), 400);
        send(
                "/api/v1/admin/alerts/" + alert + "/handle",
                token(ADMIN),
                Map.of("note", "x", "decision", "REMBOURSER", "amount", 600_000),
                409);
        send(
                "/api/v1/admin/alerts/" + alert + "/handle",
                token(CLIENT),
                Map.of("note", "x", "decision", "LIBERER"),
                403);
        // Rien n'a été décidé : l'alerte reste ouverte.
        assertThat(alert("PURCHASE_DISPUTED")).isEqualTo(alert);
    }

    // ----- bon de vente PDF et paiements (F-CLI-34, F-CLI-35) -----

    byte[] pdf(String token, String path, int expected) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1" + path)
                        .header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status()
                        .is(expected))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
    }

    static String text(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        StringBuilder text = new StringBuilder();
        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            text.append(new PdfTextExtractor(reader).getTextFromPage(page));
        }
        return text.toString().replaceAll("[\\s\u00a0]+", " ");
    }

    @Test
    void fCli34_theSaleVoucherExistsOnlyOnceTheSaleIsConcludedAndShowsThePrices() throws Exception {
        String id = blockedWithDeposit();
        pdf(token(CLIENT), "/me/purchases/" + id + "/voucher", 409);
        conclude(id, null, false, false, 200);

        byte[] voucher = pdf(token(CLIENT), "/me/purchases/" + id + "/voucher", 200);
        assertThat(new String(voucher, 0, 4)).isEqualTo("%PDF");
        String text = text(voucher);
        assertThat(text).contains("Bon de vente").contains("ACH-").contains("Acompte");
        assertThat(text).containsPattern("500\\s?000");
        // L'établissement a le même bon ; un autre client ou un autre établissement ne le voit pas.
        pdf(token(OWNER), "/owner/parkings/" + parking + "/purchases/" + id + "/voucher", 200);
        pdf(token(OTHER_OWNER), "/me/purchases/" + id + "/voucher", 404);
        pdf(token(OTHER_OWNER), "/owner/parkings/" + parking + "/purchases/" + id + "/voucher", 404);
    }

    @Test
    void fCli35_anOnlineDepositAppearsInMyPaymentsAsASale() throws Exception {
        String id = blockedWithDeposit();
        JsonNode history = getJson("/api/v1/me/payment-history", token(CLIENT));
        assertThat(history.get("payments")).hasSize(1);
        JsonNode line = history.get("payments").get(0);
        assertThat(line.get("kind").asString()).isEqualTo("VENTE");
        assertThat(line.get("reservationId").asString()).isEqualTo(id);
        assertThat(line.get("reservationReference").asString()).startsWith("ACH-");
        assertThat(line.get("amount").asLong()).isEqualTo(500_000);
    }

    @Test
    void mkt14_theWhatsAppMessageCarriesTheListingTitleAndItsReference() throws Exception {
        String id = blockedWithDeposit();
        String conversation = send("/api/v1/me/conversations", token(CLIENT), Map.of("listingId", sale), 200)
                .get("id")
                .asString();
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart(
                                "/api/v1/me/conversations/" + conversation + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .param("body", "Je suis intéressé")
                        .param("listingId", sale.toString()))
                .andExpect(status().isOk());

        String url = getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                .get("whatsappUrl")
                .asString();
        String text = java.net.URLDecoder.decode(
                url.substring(url.indexOf("?text=") + 6), java.nio.charset.StandardCharsets.UTF_8);
        String code = jdbc.sql("SELECT short_code FROM listings WHERE id = :id")
                .param("id", sale)
                .query(String.class)
                .single();
        assertThat(text).contains("Hiace à vendre").contains(code);
        assertThat(url).startsWith("https://wa.me/");
        assertThat(id).isNotBlank();
    }
}
