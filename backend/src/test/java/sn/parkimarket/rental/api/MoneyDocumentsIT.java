package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.lowagie.text.pdf.PdfReader;
import com.lowagie.text.pdf.parser.PdfTextExtractor;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.common.time.BusinessTime;

/** Étape 3.18 : date d'encaissement, reçus, historique, relevé, fiche d'un règlement et ses justificatifs. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MoneyDocumentsIT extends MoneyIT {

    private static final LocalDate TODAY = LocalDate.now(BusinessTime.ZONE);

    private ResultActions cashOn(String reservation, long amount, LocalDate date) throws Exception {
        return mvc.perform(post("/api/v1/owner/reservations/" + reservation + "/cash-received")
                .header(HttpHeaders.AUTHORIZATION, token(OWNER))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"amount\":" + amount + ",\"date\":\"" + date + "\"}"));
    }

    private ResultActions as(String phone, String path) throws Exception {
        return mvc.perform(get("/api/v1" + path).header(HttpHeaders.AUTHORIZATION, token(phone)));
    }

    private byte[] bytes(String phone, String path) throws Exception {
        return as(phone, path)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsByteArray();
    }

    private static String textOf(byte[] pdf) throws Exception {
        PdfReader reader = new PdfReader(pdf);
        StringBuilder text = new StringBuilder();
        for (int page = 1; page <= reader.getNumberOfPages(); page++) {
            text.append(new PdfTextExtractor(reader).getTextFromPage(page));
        }
        return text.toString().replaceAll("[\\s\u00a0]+", " ");
    }

    private void bookedDaysAgo(int days) {
        jdbc.sql("ALTER TABLE reservations DISABLE TRIGGER USER").update();
        jdbc.sql("UPDATE reservations SET created_at = now() - make_interval(days => :d)")
                .param("d", days)
                .update();
        jdbc.sql("ALTER TABLE reservations ENABLE TRIGGER USER").update();
    }

    private LocalDate receivedOn() {
        return jdbc.sql("SELECT (received_at AT TIME ZONE 'Africa/Dakar')::date FROM payments")
                .query(LocalDate.class)
                .single();
    }

    // ----- F-PRO-34 : date de l'encaissement -----

    @Test
    void fPro34_withoutADateTheCollectionIsToday() throws Exception {
        cash(token(OWNER), reserve("ESPECES", 0), 75_000).andExpect(status().isOk());
        assertThat(receivedOn()).isEqualTo(TODAY);
    }

    @Test
    void fPro34_aPastDateSinceTheReservationIsAccepted() throws Exception {
        String reservation = reserve("ESPECES", 0);
        bookedDaysAgo(10);
        cashOn(reservation, 75_000, TODAY.minusDays(3)).andExpect(status().isOk());
        assertThat(receivedOn()).isEqualTo(TODAY.minusDays(3));
    }

    @Test
    void fPro34_aFutureDateIsRefused() throws Exception {
        cashOn(reserve("ESPECES", 0), 75_000, TODAY.plusDays(1))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CASH_DATE"));
        assertThat(count("SELECT count(*) FROM payments WHERE status = 'ENCAISSE'"))
                .isZero();
    }

    @Test
    void fPro34_aDateBeforeTheReservationIsRefused() throws Exception {
        String reservation = reserve("ESPECES", 0);
        bookedDaysAgo(10);
        cashOn(reservation, 75_000, TODAY.minusDays(11))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CASH_DATE"));
        assertThat(count("SELECT count(*) FROM commissions")).isZero();
    }

    // ----- 8.5 : encaisser après coup -----

    @Test
    void r8_5_aFinishedDirectRentalCanStillBeCollectedAndOwesItsCommission() throws Exception {
        String reservation = reserve("ESPECES", 0);
        verifyIdentity();
        checkIn(token(OWNER), reservation).andExpect(status().isOk());
        giveBack(token(OWNER), reservation).andExpect(status().isOk());
        as(OWNER, "/owner/parkings/" + parking + "/reservations")
                .andExpect(jsonPath("$[0].status").value("TERMINEE"))
                .andExpect(jsonPath("$[0].cashAwaited").value(true));

        cash(token(OWNER), reservation, 75_000).andExpect(status().isOk());

        long rate = count("SELECT commission_rate_bp FROM reservations");
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isEqualTo(75_000 * rate / 10_000);
        as(OWNER, "/owner/parkings/" + parking + "/reservations")
                .andExpect(jsonPath("$[0].cashAwaited").value(false));
    }

    @Test
    void r8_5_aFinishedMixedRentalOwesTheCommissionLessWhatWasAlreadyRetained() throws Exception {
        policy(null, null, 20);
        String reservation = reserve("MIXTE", 0);
        jdbc.sql("ALTER TABLE reservations DISABLE TRIGGER USER").update();
        jdbc.sql("UPDATE reservations SET commission_rate_bp = 3000").update();
        jdbc.sql("ALTER TABLE reservations ENABLE TRIGGER USER").update();
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), reservation, "cle-mixte-tard"))));
        verifyIdentity();
        checkIn(token(OWNER), reservation).andExpect(status().isOk());
        giveBack(token(OWNER), reservation).andExpect(status().isOk());
        // Acompte de 15 000 : 30 % en ont été retenus à la libération, soit 4 500.
        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'RETENUE'"))
                .isEqualTo(4_500);

        cash(token(OWNER), reservation, 60_000).andExpect(status().isOk());

        assertThat(count("SELECT sum(amount) FROM commissions WHERE direction = 'DUE_PAR_PROPRIETAIRE'"))
                .isEqualTo(22_500 - 4_500);
    }

    // ----- F-CLI-24, F-PRO-34 : reçus -----

    @Test
    void fCli24_theClientDownloadsTheReceiptOfAPaidReservation() throws Exception {
        String reservation = paid(0);
        String text = textOf(bytes(CLIENT, "/me/reservations/" + reservation + "/receipt"));
        assertThat(text).contains("Reçu de réservation", "RES-", "Toyota Hiace 2020", "75 000 FCFA", "Wave");
    }

    @Test
    void fCli24_thereIsNoReceiptBeforeThePayment() throws Exception {
        as(CLIENT, "/me/reservations/" + reserve("EN_LIGNE", 0) + "/receipt")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RECEIPT_NOT_AVAILABLE"));
    }

    @Test
    void fCli24_nobodyElseGetsTheReceipt() throws Exception {
        as(OTHER_OWNER, "/me/reservations/" + paid(0) + "/receipt").andExpect(status().isNotFound());
    }

    @Test
    void fPro34_theEstablishmentDownloadsTheReceiptOfACashPayment() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 70_000).andExpect(status().isOk());
        String text = textOf(bytes(OWNER, "/owner/reservations/" + reservation + "/receipt"));
        assertThat(text).contains("Espèces", "70 000 FCFA");
        as(OTHER_OWNER, "/owner/reservations/" + reservation + "/receipt").andExpect(status().isNotFound());
    }

    // ----- F-CLI-50 : historique -----

    @Test
    void fCli50_theHistoryListsPaymentsFromBothModes() throws Exception {
        paid(0);
        cash(token(OWNER), reserve("ESPECES", 10), 70_000).andExpect(status().isOk());
        reserve("ESPECES", 20); // rien n'a encore changé de mains
        as(CLIENT, "/me/payment-history")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payments.length()").value(2))
                .andExpect(jsonPath("$.payments[?(@.channel == 'WAVE')].amount").value(75_000))
                .andExpect(
                        jsonPath("$.payments[?(@.channel == 'ESPECES')].amount").value(70_000));
        as(OTHER_OWNER, "/me/payment-history")
                .andExpect(jsonPath("$.payments.length()").value(0));
    }

    @Test
    void fCli50_theHistoryListsRefunds() throws Exception {
        policy(null, false, null);
        String reservation = paid(0);
        action(token(OWNER), "/api/v1/owner/reservations/" + reservation + "/refuse")
                .andExpect(status().isOk());
        as(CLIENT, "/me/payment-history")
                .andExpect(jsonPath("$.refunds.length()").value(1))
                .andExpect(jsonPath("$.refunds[0].amount").value(75_000));
    }

    @Test
    void fCli50_theHistoryListsDeposits() throws Exception {
        jdbc.sql("UPDATE rental_terms SET deposit = 150000").update();
        reserve("ESPECES", 0);
        as(CLIENT, "/me/payment-history")
                .andExpect(jsonPath("$.deposits.length()").value(1))
                .andExpect(jsonPath("$.deposits[0].amount").value(150_000))
                .andExpect(jsonPath("$.deposits[0].status").value("NON_PERCUE"));
    }

    // ----- 5.14, 9.7 : modules fermés, lecture des paiements existants -----

    private void features(boolean secure, boolean direct) throws Exception {
        java.util.Map<String, Boolean> state = new java.util.LinkedHashMap<>();
        state.put("subscriptions", false);
        state.put("promotions", false);
        state.put("tenders", false);
        state.put("imports", false);
        state.put("paymentSecure", secure);
        state.put("paymentDirect", direct);
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/v1/admin/features")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(state)))
                .andExpect(status().isOk());
    }

    @Test
    void s9_7_thePaymentHistoryAndTheReceiptsStayReadableWhenSecurePaymentIsDisabled() throws Exception {
        String reservation = paid(0);
        features(false, true);
        try {
            as(CLIENT, "/me/payment-history")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.payments.length()").value(1));
            String text = textOf(bytes(CLIENT, "/me/reservations/" + reservation + "/receipt"));
            assertThat(text).contains("Reçu de réservation", "75 000 FCFA");
            as(CLIENT, "/me/reservations/" + reservation).andExpect(status().isOk());
            String reference = jdbc.sql("SELECT reference FROM payments")
                    .query(String.class)
                    .single();
            as(CLIENT, "/me/payments/" + reference).andExpect(status().isOk());
            as(OTHER_OWNER, "/me/payments/" + reference).andExpect(status().isNotFound());
        } finally {
            features(true, true);
        }
    }

    @Test
    void s9_7_thePaymentHistoryAndTheReceiptsStayReadableWhenDirectPaymentIsDisabled() throws Exception {
        String reservation = reserve("ESPECES", 0);
        cash(token(OWNER), reservation, 70_000).andExpect(status().isOk());
        features(true, false);
        try {
            as(CLIENT, "/me/payment-history")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.payments.length()").value(1));
            String text = textOf(bytes(OWNER, "/owner/reservations/" + reservation + "/receipt"));
            assertThat(text).contains("Espèces", "70 000 FCFA");
        } finally {
            features(true, true);
        }
    }

    // ----- F-PRO-61 : relevé -----

    private void rate(int basisPoints) {
        jdbc.sql("ALTER TABLE reservations DISABLE TRIGGER USER").update();
        jdbc.sql("UPDATE reservations SET commission_rate_bp = :r")
                .param("r", basisPoints)
                .update();
        jdbc.sql("ALTER TABLE reservations ENABLE TRIGGER USER").update();
    }

    @Test
    void fPro61_theStatementGivesGrossCommissionAndNetPerCollection() throws Exception {
        paid(0);
        cash(token(OWNER), reserve("ESPECES", 10), 70_000).andExpect(status().isOk());
        rate(1_000);
        as(OWNER, "/owner/parkings/" + parking + "/statement")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(2))
                .andExpect(jsonPath("$.gross").value(145_000))
                .andExpect(jsonPath("$.commission").value(14_500))
                .andExpect(jsonPath("$.net").value(130_500));
    }

    @Test
    void fPro61_theStatementFollowsThePeriod() throws Exception {
        paid(0);
        jdbc.sql("UPDATE payments SET confirmed_at = now() - interval '400 days'")
                .update();
        as(OWNER, "/owner/parkings/" + parking + "/statement")
                .andExpect(jsonPath("$.lines.length()").value(0));
        as(OWNER, "/owner/parkings/" + parking + "/statement?from=" + TODAY.minusDays(500))
                .andExpect(jsonPath("$.lines.length()").value(1));
    }

    @Test
    void fPro61_theStatementExistsAsPdf() throws Exception {
        paid(0);
        rate(1_000);
        String text = textOf(bytes(OWNER, "/owner/parkings/" + parking + "/statement.pdf"));
        assertThat(text).contains("Relevé des transactions", "75 000 FCFA", "7 500 FCFA", "67 500 FCFA");
    }

    // ----- F-ADM-33, F-PRO-63 : fiche d'un règlement et justificatifs -----

    private String settle() throws Exception {
        cash(token(OWNER), reserve("ESPECES", 0), 75_000).andExpect(status().isOk());
        jdbc.sql("UPDATE commissions SET blocked_at = NULL").update();
        long due = count("SELECT sum(amount) FROM commissions WHERE status = 'A_REGLER'");
        String body = mvc.perform(post("/api/v1/admin/owners/" + owner + "/settlements")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"direction\":\"PROPRIETAIRE_VERSE\",\"amount\":" + due + ",\"method\":\"WAVE\"}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("id").asString();
    }

    private String addProof(String settlement) throws Exception {
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB), "png", png);
        String body = mvc.perform(multipart("/api/v1/admin/settlements/" + settlement + "/documents")
                        .file(new MockMultipartFile("file", "recu-wave.png", "image/png", png.toByteArray()))
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return json.readTree(body).get("documents").get(0).get("id").asString();
    }

    @Test
    void fAdm33_theSheetListsTheTransactionsTheSettlementSettled() throws Exception {
        String settlement = settle();
        as(ADMIN, "/admin/settlements/" + settlement)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.lines[0].kind").value("COMMISSION"))
                .andExpect(jsonPath("$.lines[0].reference").value(jsonPathReference()));
    }

    private String jsonPathReference() {
        return jdbc.sql("SELECT reference FROM reservations")
                .query(String.class)
                .single();
    }

    @Test
    void fAdm33_theListSurvivesAReversalAndTheCorrectionShowsItToo() throws Exception {
        String settlement = settle();
        String body = mvc.perform(post("/api/v1/admin/settlements/" + settlement + "/reverse")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Saisi deux fois\"}"))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String correction = json.readTree(body).get("id").asString();
        as(ADMIN, "/admin/settlements/" + settlement)
                .andExpect(jsonPath("$.lines.length()").value(1));
        as(ADMIN, "/admin/settlements/" + correction)
                .andExpect(jsonPath("$.lines.length()").value(1));
    }

    @Test
    void fAdm33_aProofIsStoredPrivatelyAndReadByTheAdministrator() throws Exception {
        String settlement = settle();
        String document = addProof(settlement);
        assertThat(jdbc.sql("SELECT public_id FROM settlement_documents")
                        .query(String.class)
                        .single())
                .startsWith("parkimarket/documents/reglements/" + owner + "/");
        as(ADMIN, "/admin/settlements/" + settlement + "/documents/" + document)
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "private, no-store"));
    }

    @Test
    void fPro63_theOwnerSeesTheSheetAndItsProof() throws Exception {
        String settlement = settle();
        String document = addProof(settlement);
        as(OWNER, "/owner/settlements/" + settlement)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.lines.length()").value(1))
                .andExpect(jsonPath("$.documents.length()").value(1));
        assertThat(bytes(OWNER, "/owner/settlements/" + settlement + "/documents/" + document))
                .isNotEmpty();
    }

    @Test
    void fPro63_anotherOwnerSeesNeitherTheSheetNorTheProof() throws Exception {
        String settlement = settle();
        String document = addProof(settlement);
        as(OTHER_OWNER, "/owner/settlements/" + settlement).andExpect(status().isNotFound());
        as(OTHER_OWNER, "/owner/settlements/" + settlement + "/documents/" + document)
                .andExpect(status().isNotFound());
        as(CLIENT, "/admin/settlements/" + settlement + "/documents/" + document)
                .andExpect(status().isForbidden());
    }
}
