package sn.parkimarket.rental.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import sn.parkimarket.listing.api.SearchData;
import sn.parkimarket.sale.application.OfferService;
import tools.jackson.databind.JsonNode;

/** Aides communes aux tests de vente : annonce de vente négociable avec acompte, appels et dates. */
abstract class SaleSupport extends MoneyIT {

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
}
