package sn.parkimarket.listing.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.util.UUID;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import sn.parkimarket.TestcontainersConfiguration;

/** SEO-04, MKT-13 : l'image de partage d'une annonce visible, jamais d'une annonce cachée. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class ShareImageIT {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private JdbcClient jdbc;

    private UUID listing;

    @BeforeEach
    void oneListing() {
        clear();
        SearchData.establishment(jdbc, "Dakar", "parc-image", true);
        SearchData.listing(
                jdbc,
                "parc-image",
                "Hiace",
                "LOCATION",
                "Toyota Hiace 2020",
                40000,
                2020,
                "DIESEL",
                "MANUELLE",
                true,
                null);
        listing = jdbc.sql("SELECT id FROM listings").query(UUID.class).single();
    }

    @AfterEach
    void clear() {
        SearchData.clear(jdbc);
    }

    @Test
    void mkt13_aVisibleListingGivesAPngOf1200By630() throws Exception {
        byte[] png = mvc.perform(get("/api/v1/public/listings/" + listing + "/share-image"))
                .andExpect(status().isOk())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.header()
                        .string("Content-Type", "image/png"))
                .andReturn()
                .getResponse()
                .getContentAsByteArray();

        BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
        assertThat(image.getWidth()).isEqualTo(1200);
        assertThat(image.getHeight()).isEqualTo(630);
    }

    @Test
    void rg04_aHiddenListingGivesNoImage() throws Exception {
        jdbc.sql("UPDATE parkings SET status = 'SUSPENDU'").update();

        mvc.perform(get("/api/v1/public/listings/" + listing + "/share-image")).andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/public/listings/" + UUID.randomUUID() + "/share-image"))
                .andExpect(status().isNotFound());
    }
}
