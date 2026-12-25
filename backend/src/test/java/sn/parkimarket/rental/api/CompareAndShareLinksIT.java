package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.ResultActions;
import sn.parkimarket.TestcontainersConfiguration;

/**
 * F-CLI-18 : comparer jusqu'à 3 véhicules de la même offre. MKT-15 : liens UTM prêts à copier dans l'espace de
 * l'établissement.
 */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class CompareAndShareLinksIT extends MoneyIT {

    private static final String MANAGER = "+221775920041";

    @AfterEach
    void restore() {
        jdbc.sql("DELETE FROM parking_managers").update();
        setting("compare.max_vehicles", "3");
        setting(
                "marketing.utm_channels",
                "[\"facebook|social|Facebook\",\"instagram|social|Instagram\",\"whatsapp|status|Statut WhatsApp\"]");
        setting("marketing.utm_campaign_prefix", "annonce");
    }

    private void setting(String key, String value) {
        jdbc.sql("UPDATE settings SET value = :v WHERE key = :k")
                .param("v", value)
                .param("k", key)
                .update();
    }

    /** Une annonce en ligne de plus, sur un nouveau véhicule de l'établissement (créé par import). */
    private String another(String plate, String type, String code, long price) throws Exception {
        String file = "Marque;Modèle;Immatriculation\nToyota;Hiace;" + plate + "\n";
        mvc.perform(multipart("/api/v1/owner/parkings/" + parking + "/vehicles/import")
                        .file(new MockMultipartFile("file", "v.csv", "text/csv", file.getBytes(StandardCharsets.UTF_8)))
                        .param("preview", "false")
                        .header(HttpHeaders.AUTHORIZATION, token(OWNER)))
                .andExpect(status().isOk());
        String vehicle = jdbc.sql("SELECT CAST(id AS text) FROM vehicles WHERE plate_number = :p")
                .param("p", plate.replace("-", ""))
                .query(String.class)
                .single();
        String id = jdbc.sql("""
                        INSERT INTO listings (vehicle_id, parking_id, type, status, title, short_code, published_at)
                        SELECT v.id, v.parking_id, :type, 'PUBLIEE', :title, :code, now()
                        FROM vehicles v WHERE CAST(v.id AS text) = :vehicle
                        RETURNING CAST(id AS text)
                        """)
                .param("type", type)
                .param("title", "Toyota Hiace " + code)
                .param("code", code)
                .param("vehicle", vehicle)
                .query(String.class)
                .single();
        if (type.equals("LOCATION")) {
            jdbc.sql("INSERT INTO rental_terms (listing_id, price_per_day, min_days, max_days)"
                            + " VALUES (CAST(:id AS uuid), :price, 1, 30)")
                    .param("id", id)
                    .param("price", price)
                    .update();
        } else {
            jdbc.sql("INSERT INTO sale_terms (listing_id, price) VALUES (CAST(:id AS uuid), :price)")
                    .param("id", id)
                    .param("price", price)
                    .update();
        }
        return id;
    }

    private ResultActions compare(String... ids) throws Exception {
        var request = get("/api/v1/public/listings/compare");
        for (String id : ids) {
            request.param("ids", id);
        }
        return mvc.perform(request);
    }

    private ResultActions links(String phone) throws Exception {
        var request = get("/api/v1/owner/parkings/" + parking + "/share-links");
        if (phone != null) {
            request.header(HttpHeaders.AUTHORIZATION, token(phone));
        }
        return mvc.perform(request);
    }

    @Test
    void fCli18_twoRentalsAreComparedSideBySideInTheOrderAsked() throws Exception {
        String second = another("DK-7001-AB", "LOCATION", "CMP00001", 45_000);
        compare(second, listing.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(second))
                .andExpect(jsonPath("$[0].rental.pricePerDay").value(45_000))
                .andExpect(jsonPath("$[1].id").value(listing.toString()))
                .andExpect(jsonPath("$[0].vehicle.brandName").exists())
                .andExpect(jsonPath("$[0].parking.name").exists());
    }

    @Test
    void fCli18_threeVehiclesAtMostAndTheLimitIsASetting() throws Exception {
        String b = another("DK-7001-AB", "LOCATION", "CMP00001", 45_000);
        String c = another("DK-7002-AB", "LOCATION", "CMP00002", 50_000);
        String d = another("DK-7003-AB", "LOCATION", "CMP00003", 55_000);
        compare(listing.toString(), b, c)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3));
        compare(listing.toString(), b, c, d)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMPARE_LIMIT"));
        // Le plafond n'est pas dans le code : l'administrateur le règle.
        setting("compare.max_vehicles", "4");
        compare(listing.toString(), b, c, d)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
    }

    @Test
    void fCli18_theLimitIsPublishedForTheScreenAndFollowsTheSetting() throws Exception {
        mvc.perform(get("/api/v1/public/listings/compare/limit"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.max").value(3));
        setting("compare.max_vehicles", "2");
        mvc.perform(get("/api/v1/public/listings/compare/limit"))
                .andExpect(jsonPath("$.max").value(2));
    }

    @Test
    void fCli18_aRentalAndASaleCannotBeComparedTogether() throws Exception {
        String sale = another("DK-7001-AB", "VENTE", "CMP00001", 9_000_000);
        compare(listing.toString(), sale)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMPARE_TYPE"));
        compare(sale)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].sale.price").value(9_000_000));
    }

    @Test
    void fCli18_nothingToCompareIsRefused() throws Exception {
        compare().andExpect(status().isBadRequest());
    }

    @Test
    void fCli18_aListingNoLongerOnlineIsLeftOutAndTheSameIdCountsOnce() throws Exception {
        String b = another("DK-7001-AB", "LOCATION", "CMP00001", 45_000);
        jdbc.sql("UPDATE listings SET status = 'SUSPENDUE' WHERE CAST(id AS text) = :id")
                .param("id", b)
                .update();
        compare(listing.toString(), b, listing.toString())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(listing.toString()));
    }

    @Test
    void fCli18_theComparisonNeverShowsThePlateNorTheChassis() throws Exception {
        String body = compare(listing.toString()).andReturn().getResponse().getContentAsString();
        assertThat(body).doesNotContain("plateNumber").doesNotContain("chassis").doesNotContain("DK123AB");
    }

    @Test
    void mkt15_eachOnlineListingGetsOneCopyReadyLinkPerChannelWithUtmParameters() throws Exception {
        String second = another("DK-7001-AB", "LOCATION", "CMP00001", 45_000);
        String draft = another("DK-7002-AB", "LOCATION", "CMP00002", 50_000);
        jdbc.sql("UPDATE listings SET status = 'BROUILLON' WHERE CAST(id AS text) = :id")
                .param("id", draft)
                .update();
        String site = jdbc.sql("SELECT value FROM settings WHERE key = 'seo.site_url'")
                .query(String.class)
                .single();

        String body = links(OWNER)
                .andExpect(status().isOk())
                // Le brouillon n'a pas de lien : il n'est pas en ligne.
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.listingId == '" + draft + "')]").isEmpty())
                .andExpect(jsonPath("$[0].links.length()").value(3))
                .andReturn()
                .getResponse()
                .getContentAsString();
        var node = json.readTree(body);
        for (var item : node) {
            if (!item.get("listingId").asString().equals(second)) {
                continue;
            }
            List<String> urls = new java.util.ArrayList<>();
            item.get("links").forEach(link -> urls.add(link.get("url").asString()));
            assertThat(urls.get(0))
                    .startsWith(site + "/vehicule/")
                    .endsWith("-CMP00001?utm_source=facebook&utm_medium=social&utm_campaign=annonce-cmp00001");
            assertThat(urls.get(1)).contains("utm_source=instagram&utm_medium=social");
            assertThat(urls.get(2)).contains("utm_source=whatsapp&utm_medium=status");
            assertThat(item.get("links").get(2).get("label").asString()).isEqualTo("Statut WhatsApp");
        }
    }

    @Test
    void mkt15_channelsAndCampaignNameComeFromTheSettings() throws Exception {
        setting("marketing.utm_channels", "[\"tiktok|video|TikTok\"]");
        setting("marketing.utm_campaign_prefix", "noel");
        links(OWNER)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].links.length()").value(1))
                .andExpect(jsonPath("$[0].links[0].label").value("TikTok"))
                .andExpect(jsonPath("$[0].links[0].url")
                        .value(org.hamcrest.Matchers.containsString(
                                "utm_source=tiktok&utm_medium=video&utm_campaign=noel-")));
    }

    @Test
    void mkt15_theLinkCarriesTheSourceAndCampaignThatVisitTrackingKeeps() throws Exception {
        // TrackingIT prouve que utm_source et utm_campaign d'une arrivée se retrouvent sur la réservation ; ici, le
        // lien les porte.
        String url = json.readTree(links(OWNER).andReturn().getResponse().getContentAsString())
                .get(0)
                .get("links")
                .get(0)
                .get("url")
                .asString();
        assertThat(url).contains("utm_source=facebook").contains("utm_campaign=annonce-");
    }

    @Test
    void mkt15_onlyTheTeamOfTheEstablishmentSeesTheLinks() throws Exception {
        links(OTHER_OWNER).andExpect(status().isNotFound());
        links(CLIENT).andExpect(status().isForbidden());
        links(null).andExpect(status().isUnauthorized());
        links(OWNER).andExpect(status().isOk());
    }
}
