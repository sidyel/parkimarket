package sn.parkimarket.rental.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;

/** MKT-12 : le flux catalogue de Meta ne contient que les annonces visibles, avec leur prix en XOF. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class MetaFeedIT extends SaleSupport {

    String feed() throws Exception {
        return mvc.perform(get("/api/v1/public/feeds/meta-vehicles.xml"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    @Test
    void mkt12_aVisibleListingIsInTheFeedWithItsPriceAndLink() throws Exception {
        String code = jdbc.sql("SELECT short_code FROM listings WHERE id = :id")
                .param("id", sale)
                .query(String.class)
                .single();
        String xml = feed();
        assertThat(xml).contains("<g:id>" + code + "</g:id>");
        assertThat(xml).containsPattern("<g:price>\\d+ XOF</g:price>");
        assertThat(xml).contains("<g:availability>in stock</g:availability>");
        assertThat(xml).contains("/vehicule/").contains("<g:offer_type>SALE</g:offer_type>");
    }

    @Test
    void mkt12_anArchivedOrSuspendedListingLeavesTheFeed() throws Exception {
        jdbc.sql("UPDATE listings SET status = 'SUSPENDUE'").update();
        assertThat(feed()).doesNotContain("<item>");
    }
}
