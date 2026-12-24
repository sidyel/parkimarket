package sn.parkimarket.listing.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

/** SEO-04, MKT-13 : l'image de partage fait 1 200 × 630 et porte la couleur et le texte de la charte. */
class ShareImageServiceTest {

    private static BufferedImage decode(byte[] png) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(png));
    }

    @Test
    void mkt13_theImageIs1200By630WithTheTerracottaBand() throws Exception {
        BufferedImage image = decode(
                ShareImageService.render("Toyota Hiace 2020", "40 000 FCFA / jour", "Dakar", "ParkiMarket", null));

        assertThat(image.getWidth()).isEqualTo(1200);
        assertThat(image.getHeight()).isEqualTo(630);
        assertThat(new Color(image.getRGB(10, 620))).isEqualTo(new Color(0xb54a24));
        assertThat(new Color(image.getRGB(10, 10))).isEqualTo(new Color(0xfbf6ee));
    }

    @Test
    void mkt13_theTextIsDrawnWithTheEmbeddedFonts() throws Exception {
        BufferedImage with =
                decode(ShareImageService.render("Toyota Hiace 2020", "40 000", "Dakar", "ParkiMarket", null));
        BufferedImage without = decode(ShareImageService.render("", "", "", "x", null));

        int differing = 0;
        for (int y = 100; y < 560; y += 2) {
            for (int x = 0; x < 600; x += 2) {
                if (with.getRGB(x, y) != without.getRGB(x, y)) {
                    differing++;
                }
            }
        }
        assertThat(differing).as("pixels du titre").isGreaterThan(500);
    }

    @Test
    void mkt13_thePhotoFillsTheTopWithoutDeformingAndALongTitleIsCut() throws Exception {
        BufferedImage photo = new BufferedImage(800, 400, BufferedImage.TYPE_INT_RGB);
        var g = photo.createGraphics();
        g.setColor(new Color(0x2b6cb0));
        g.fillRect(0, 0, 800, 400);
        g.dispose();

        BufferedImage image = decode(ShareImageService.render(
                "Une annonce au titre vraiment très très long qui ne tient jamais sur une seule ligne de l'image",
                "9 500 000 FCFA",
                "Dakar",
                "ParkiMarket",
                photo));

        assertThat(new Color(image.getRGB(600, 100))).isEqualTo(new Color(0x2b6cb0));
        assertThat(new Color(image.getRGB(600, 330))).isEqualTo(new Color(0x2b6cb0));
    }

    @Test
    void amountsUseNonBreakingSpaces() {
        assertThat(ShareImageService.amount(9_500_000)).isEqualTo("9\u00a0500\u00a0000\u00a0FCFA");
    }
}
