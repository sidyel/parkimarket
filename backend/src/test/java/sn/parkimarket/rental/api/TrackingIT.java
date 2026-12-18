package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import sn.parkimarket.TestcontainersConfiguration;
import sn.parkimarket.rental.application.PurchaseTrackingService;
import sn.parkimarket.tracking.application.MetaConversionsGateway;

/** MKT-01, MKT-05, MKT-10, MKT-11, 15.6 : identifiants lus en base, rien sans drapeau, événement serveur dédoublonné. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class TrackingIT extends MoneyIT {

    @MockitoBean
    private MetaConversionsGateway meta;

    @Autowired
    private PurchaseTrackingService tracking;

    @Autowired
    private sn.parkimarket.tracking.application.MarketingEventService marketing;

    private void settings(Map<String, String> values) throws Exception {
        mvc.perform(put("/api/v1/admin/settings")
                        .header(HttpHeaders.AUTHORIZATION, token(ADMIN))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(values)))
                .andExpect(status().isOk());
    }

    private String bookWithConsent(boolean consent, int offset) throws Exception {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("listingId", listing);
        body.put("start", DAY.plusDays(offset).atTime(8, 0).toString());
        body.put("end", DAY.plusDays(offset + 3).atTime(8, 0).toString());
        body.put("withChauffeur", false);
        body.put("paymentMode", "EN_LIGNE");
        body.put("utmSource", "facebook");
        body.put("utmCampaign", "noel-2026");
        body.put("adsConsent", consent);
        String response = mvc.perform(post("/api/v1/me/reservations")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(body)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String id = json.readTree(response).get("id").asString();
        webhook(gateway.succeed(providerRef(pay(token(CLIENT), id, "cle-mesure-" + offset))));
        return id;
    }

    @Test
    void mkt01_nothingIsPublishedWhileTheFlagsAreOffOrTheIdentifiersMissing() throws Exception {
        mvc.perform(get("/api/v1/public/tracking"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.google").doesNotExist())
                .andExpect(jsonPath("$.meta").doesNotExist());
        // Un drapeau sans identifiant ne publie rien non plus.
        settings(Map.of("tracking.google", "true", "tracking.meta", "true"));
        mvc.perform(get("/api/v1/public/tracking"))
                .andExpect(jsonPath("$.google").doesNotExist())
                .andExpect(jsonPath("$.meta").doesNotExist());
        // Les identifiants viennent de la base, saisis par l'administrateur.
        settings(Map.of(
                "tracking.gtm_id", "GTM-ABC1234",
                "tracking.ga4_id", "G-ABCDE12345",
                "tracking.meta_pixel_id", "123456789"));
        mvc.perform(get("/api/v1/public/tracking"))
                .andExpect(jsonPath("$.google.gtmId").value("GTM-ABC1234"))
                .andExpect(jsonPath("$.google.ga4Id").value("G-ABCDE12345"))
                .andExpect(jsonPath("$.meta.pixelId").value("123456789"));
        settings(Map.of("tracking.meta", "false"));
        mvc.perform(get("/api/v1/public/tracking")).andExpect(jsonPath("$.meta").doesNotExist());
        settings(Map.of("tracking.google", "false"));
        mvc.perform(get("/api/v1/public/tracking"))
                .andExpect(jsonPath("$.google").doesNotExist());
    }

    @Test
    void mkt05_theSourceAndCampaignAreKeptOnTheReservation() throws Exception {
        String id = bookWithConsent(false, 0);
        assertThat(jdbc.sql("SELECT utm_source || '/' || utm_campaign FROM reservations WHERE id = CAST(:id AS uuid)")
                        .param("id", id)
                        .query(String.class)
                        .single())
                .isEqualTo("facebook/noel-2026");
    }

    @Test
    void mkt10_aConfirmedPurchaseIsSentOnceWithTheSharedEventIdAndOnlyWhenTheClientAccepted() throws Exception {
        settings(Map.of("tracking.meta", "true", "tracking.meta_pixel_id", "123456789"));
        String accepted = bookWithConsent(true, 0);
        bookWithConsent(false, 10);

        assertThat(tracking.sendPending()).isEqualTo(1);
        ArgumentCaptor<MetaConversionsGateway.Purchase> sent =
                ArgumentCaptor.forClass(MetaConversionsGateway.Purchase.class);
        verify(meta).send(sent.capture());
        assertThat(sent.getValue().eventId()).isEqualTo("purchase-" + accepted);
        assertThat(sent.getValue().pixelId()).isEqualTo("123456789");
        assertThat(sent.getValue().value()).isEqualTo(75_000);
        // Haché, jamais l'identifiant en clair.
        assertThat(sent.getValue().externalIdHash()).hasSize(64).matches("[0-9a-f]+");
        assertThat(sent.getValue().sourceUrl()).doesNotContain("@");
        assertThat(tracking.sendPending()).isZero();
    }

    @Test
    void mkt10_nothingIsSentWhileTheMetaFlagIsOffAndAFailedSendIsRetried() throws Exception {
        bookWithConsent(true, 0);
        assertThat(tracking.sendPending()).isZero();
        verify(meta, times(0)).send(any(MetaConversionsGateway.Purchase.class));

        settings(Map.of("tracking.meta", "true", "tracking.meta_pixel_id", "123456789"));
        doThrow(new IllegalStateException("réseau")).when(meta).send(any(MetaConversionsGateway.Purchase.class));
        assertThat(tracking.sendPending()).isZero();
        reset(meta);
        assertThat(tracking.sendPending()).isEqualTo(1);
    }

    private void report(String kind, String eventId, boolean consent, int expected) throws Exception {
        mvc.perform(post("/api/v1/me/tracking/events")
                        .header(HttpHeaders.AUTHORIZATION, token(CLIENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json.writeValueAsString(
                                Map.of("kind", kind, "eventId", eventId, "adsConsent", consent))))
                .andExpect(status().is(expected));
    }

    @Test
    void mkt10_addToWishlistIsSentOnceWithThePixelEventIdAndOnlyWithAdsConsent() throws Exception {
        settings(Map.of("tracking.meta", "true", "tracking.meta_pixel_id", "123456789"));
        String pixelId = "wishlist-" + listing;
        report("WISHLIST", pixelId, true, 204);
        report("WISHLIST", pixelId, true, 204); // le navigateur réessaie : un seul envoi
        report("WISHLIST", "wishlist-" + java.util.UUID.randomUUID(), false, 204); // sans accord : rien
        report("WISHLIST", "lead-" + listing, true, 400); // identifiant d'un autre type

        assertThat(marketing.sendPending()).isEqualTo(1);
        ArgumentCaptor<MetaConversionsGateway.Event> sent = ArgumentCaptor.forClass(MetaConversionsGateway.Event.class);
        verify(meta).send(sent.capture());
        assertThat(sent.getValue().eventId()).isEqualTo(pixelId);
        assertThat(sent.getValue().name()).isEqualTo("AddToWishlist");
        assertThat(sent.getValue().externalIdHash()).hasSize(64).matches("[0-9a-f]+");
        assertThat(marketing.sendPending()).isZero();
    }

    @Test
    void mkt10_aLeadIsSentOnceWithThePixelEventIdAndOnlyWithAdsConsent() throws Exception {
        settings(Map.of("tracking.meta", "true", "tracking.meta_pixel_id", "123456789"));
        String pixelId = "lead-" + java.util.UUID.randomUUID();
        report("LEAD", pixelId, true, 204);
        report("LEAD", pixelId, true, 204);
        report("LEAD", "lead-" + java.util.UUID.randomUUID(), false, 204);

        assertThat(marketing.sendPending()).isEqualTo(1);
        ArgumentCaptor<MetaConversionsGateway.Event> sent = ArgumentCaptor.forClass(MetaConversionsGateway.Event.class);
        verify(meta).send(sent.capture());
        assertThat(sent.getValue().eventId()).isEqualTo(pixelId);
        assertThat(sent.getValue().name()).isEqualTo("Lead");
        assertThat(marketing.sendPending()).isZero();
    }

    @Test
    void mkt10_marketingEventsWaitWhileTheMetaFlagIsOffAndAFailedSendIsRetried() throws Exception {
        report("LEAD", "lead-" + java.util.UUID.randomUUID(), true, 204);
        assertThat(marketing.sendPending()).isZero();
        verify(meta, times(0)).send(any(MetaConversionsGateway.Event.class));

        settings(Map.of("tracking.meta", "true", "tracking.meta_pixel_id", "123456789"));
        doThrow(new IllegalStateException("réseau")).when(meta).send(any(MetaConversionsGateway.Event.class));
        assertThat(marketing.sendPending()).isZero();
        reset(meta);
        assertThat(marketing.sendPending()).isEqualTo(1);
    }

    @Test
    void mkt10_anAnonymousVisitorCannotReportAnEvent() throws Exception {
        mvc.perform(post("/api/v1/me/tracking/events")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"kind\":\"LEAD\",\"eventId\":\"lead-x\",\"adsConsent\":true}"))
                .andExpect(status().isUnauthorized());
    }
}
