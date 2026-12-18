package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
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
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.sale.application.OfferService;
import tools.jackson.databind.JsonNode;

/** F-CLI-31, F-CLI-32, F-PRO-40 : essais et offres de prix sur une annonce de vente. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class SaleIT extends MoneyIT {

    static final long PRICE = 8_000_000;

    @Autowired
    OfferService offerService;

    UUID sale;

    @BeforeEach
    void saleListing() {
        SearchData.listing(
                jdbc, "parc-argent", "Hiace", "VENTE", "Hiace à vendre", PRICE, 2019, "DIESEL", "MANUELLE", true, null);
        sale = jdbc.sql("SELECT id FROM listings WHERE type = 'VENTE'")
                .query(UUID.class)
                .single();
        jdbc.sql("UPDATE sale_terms SET negotiable = true, deposit_amount = 500000")
                .update();
    }

    JsonNode send(String path, String token, Object body, int expected) throws Exception {
        var request = org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                .header(HttpHeaders.AUTHORIZATION, token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
        }
        var response = mvc.perform(request)
                .andExpect(status().is(expected))
                .andReturn()
                .getResponse();
        return json.readTree(response.getContentAsString());
    }

    JsonNode getJson(String path, String token) throws Exception {
        return json.readTree(mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString());
    }

    String at(int days) {
        return Instant.now().plus(days, ChronoUnit.DAYS).toString();
    }

    String staff(String suffix) {
        return "/api/v1/owner/parkings/" + parking + suffix;
    }

    String drive(int days) throws Exception {
        return send("/api/v1/me/test-drives", token(CLIENT), Map.of("listingId", sale, "proposedAt", at(days)), 201)
                .get("id")
                .asString();
    }

    String offer(long amount) throws Exception {
        return send("/api/v1/me/offers", token(CLIENT), Map.of("listingId", sale, "amount", amount), 201)
                .get("id")
                .asString();
    }

    // ----- essais -----

    @Test
    void fCli31_aConfirmedTestDriveOpensTheContacts() throws Exception {
        String conversation = send("/api/v1/me/conversations", token(CLIENT), Map.of("listingId", sale), 200)
                .get("id")
                .asString();
        assertThat(getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                        .get("contactsHidden")
                        .asBoolean())
                .isTrue();

        String id = drive(2);
        send(staff("/test-drives/" + id + "/confirm"), token(OWNER), null, 200);

        assertThat(getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                        .get("contactsHidden")
                        .asBoolean())
                .isFalse();
        assertThat(getJson("/api/v1/me/test-drives", token(CLIENT))
                        .get(0)
                        .get("status")
                        .asString())
                .isEqualTo("CONFIRMEE");
    }

    @Test
    void fCli31_aRequestedTestDriveDoesNotOpenTheContactsYet() throws Exception {
        drive(2);
        assertThat(count("SELECT count(*) FROM test_drive_requests WHERE status = 'CONFIRMEE'"))
                .isZero();
        String conversation = send("/api/v1/me/conversations", token(CLIENT), Map.of("listingId", sale), 200)
                .get("id")
                .asString();
        assertThat(getJson("/api/v1/me/conversations/" + conversation, token(CLIENT))
                        .get("contactsHidden")
                        .asBoolean())
                .isTrue();
    }

    @Test
    void fCli31_onlyOneOpenRequestAndNoPastDate() throws Exception {
        drive(2);
        send("/api/v1/me/test-drives", token(CLIENT), Map.of("listingId", sale, "proposedAt", at(3)), 409);
        send("/api/v1/me/test-drives", token(OTHER_OWNER), Map.of("listingId", sale, "proposedAt", at(-1)), 409);
    }

    @Test
    void fPro40_theEstablishmentProposesAnotherDateAndTheClientAccepts() throws Exception {
        String id = drive(2);
        JsonNode proposed =
                send(staff("/test-drives/" + id + "/propose"), token(OWNER), Map.of("proposedAt", at(5)), 200);
        assertThat(proposed.get("status").asString()).isEqualTo("AUTRE_DATE");
        // L'établissement ne peut plus confirmer la date d'origine.
        send(staff("/test-drives/" + id + "/confirm"), token(OWNER), null, 409);

        JsonNode accepted = send("/api/v1/me/test-drives/" + id + "/accept", token(CLIENT), null, 200);

        assertThat(accepted.get("status").asString()).isEqualTo("CONFIRMEE");
        assertThat(Instant.parse(accepted.get("confirmedAt").asString()).truncatedTo(ChronoUnit.MILLIS))
                .isEqualTo(Instant.parse(proposed.get("counterAt").asString()).truncatedTo(ChronoUnit.MILLIS));
    }

    @Test
    void fPro40_aRefusedOrCancelledRequestCannotBeConfirmed() throws Exception {
        String refused = drive(2);
        send(staff("/test-drives/" + refused + "/refuse"), token(OWNER), null, 200);
        send(staff("/test-drives/" + refused + "/confirm"), token(OWNER), null, 409);
        String cancelled = drive(3);
        send("/api/v1/me/test-drives/" + cancelled + "/cancel", token(CLIENT), null, 200);
        send(staff("/test-drives/" + cancelled + "/confirm"), token(OWNER), null, 409);
    }

    @Test
    void sec03_anotherEstablishmentAndAnotherClientCannotTouchATestDrive() throws Exception {
        String id = drive(2);
        send(staff("/test-drives/" + id + "/confirm"), token(OTHER_OWNER), null, 404);
        send("/api/v1/me/test-drives/" + id + "/cancel", token(OTHER_OWNER), null, 404);
    }

    // ----- offres -----

    @Test
    void fCli32_anOfferNeedsANegotiableListingAndALowerPrice() throws Exception {
        send("/api/v1/me/offers", token(CLIENT), Map.of("listingId", sale, "amount", PRICE), 409);
        send("/api/v1/me/offers", token(CLIENT), Map.of("listingId", sale, "amount", PRICE + 1), 409);
        jdbc.sql("UPDATE sale_terms SET negotiable = false").update();
        JsonNode refused =
                send("/api/v1/me/offers", token(CLIENT), Map.of("listingId", sale, "amount", 7_000_000), 409);
        assertThat(refused.get("code").asString()).isEqualTo(OfferService.NOT_NEGOTIABLE);
    }

    @Test
    void fCli32_oneActiveOfferPerClientAndListing() throws Exception {
        offer(7_000_000);
        JsonNode second = send("/api/v1/me/offers", token(CLIENT), Map.of("listingId", sale, "amount", 7_200_000), 409);
        assertThat(second.get("code").asString()).isEqualTo(OfferService.ALREADY_ACTIVE);
        // Garanti aussi par la base.
        org.assertj.core.api.Assertions.assertThatThrownBy(
                        () -> jdbc.sql("INSERT INTO price_offers (client_id, listing_id,"
                                        + " parking_id, amount, status, expires_at) SELECT client_id, listing_id, parking_id, 1,"
                                        + " 'EN_ATTENTE', now() FROM price_offers")
                                .update())
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    @Test
    void fPro40_acceptingAnOfferFixesTheNegotiatedPriceForTheSettingDuration() throws Exception {
        String id = offer(7_000_000);

        JsonNode accepted = send(staff("/offers/" + id + "/accept"), token(OWNER), null, 200);

        assertThat(accepted.get("status").asString()).isEqualTo("ACCEPTEE");
        assertThat(accepted.get("agreedAmount").asLong()).isEqualTo(7_000_000);
        Instant until = Instant.parse(accepted.get("expiresAt").asString());
        assertThat(until)
                .isBetween(
                        Instant.now().plus(71, ChronoUnit.HOURS), Instant.now().plus(73, ChronoUnit.HOURS));
        assertThat(offerService.agreedPrice(id(CLIENT), sale)).isPresent();
    }

    @Test
    void fPro40_aCounterOfferStaysBetweenTheOfferAndTheListedPriceAndTheClientDecides() throws Exception {
        String id = offer(7_000_000);
        send(staff("/offers/" + id + "/counter"), token(OWNER), Map.of("amount", 6_900_000), 409);
        send(staff("/offers/" + id + "/counter"), token(OWNER), Map.of("amount", PRICE + 1), 409);

        JsonNode counter = send(staff("/offers/" + id + "/counter"), token(OWNER), Map.of("amount", 7_600_000), 200);
        assertThat(counter.get("status").asString()).isEqualTo("CONTRE_OFFRE");
        // L'établissement ne peut plus accepter : la réponse est au client.
        send(staff("/offers/" + id + "/accept"), token(OWNER), null, 409);

        JsonNode accepted = send("/api/v1/me/offers/" + id + "/accept", token(CLIENT), null, 200);
        assertThat(accepted.get("agreedAmount").asLong()).isEqualTo(7_600_000);
    }

    @Test
    void fCli32_theClientCanRefuseACounterOfferAndThenMakeANewOffer() throws Exception {
        String id = offer(7_000_000);
        send(staff("/offers/" + id + "/counter"), token(OWNER), Map.of("amount", 7_600_000), 200);

        assertThat(send("/api/v1/me/offers/" + id + "/cancel", token(CLIENT), null, 200)
                        .get("status")
                        .asString())
                .isEqualTo("REFUSEE");
        offer(7_100_000);
    }

    @Test
    void fCli32_anOfferWithoutAnswerExpiresAtItsDeadline() throws Exception {
        String id = offer(7_000_000);
        assertThat(offerService.expireDue()).isZero();

        jdbc.sql("UPDATE price_offers SET expires_at = now() - interval '1 minute'")
                .update();

        assertThat(offerService.expireDue()).isEqualTo(1);
        assertThat(count("SELECT count(*) FROM price_offers WHERE status = 'EXPIREE'"))
                .isEqualTo(1);
        send(staff("/offers/" + id + "/accept"), token(OWNER), null, 409);
    }

    @Test
    void sec03_anotherEstablishmentCannotAnswerAnOffer() throws Exception {
        String id = offer(7_000_000);
        send(staff("/offers/" + id + "/accept"), token(OTHER_OWNER), null, 404);
        send("/api/v1/me/offers/" + id + "/cancel", token(OTHER_OWNER), null, 404);
    }
}
