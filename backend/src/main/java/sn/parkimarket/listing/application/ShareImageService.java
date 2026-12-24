package sn.parkimarket.listing.application;

import java.awt.Color;
import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.imageio.ImageIO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.listing.domain.ListingType;

/**
 * SEO-04, MKT-13 : l'image de partage d'une annonce, 1 200 × 630 : la photo, le titre, le prix et le nom de la
 * plateforme, dans les polices et les couleurs de la charte (Syne, Figtree, terracotta). Les polices sont dans le
 * jar : l'image est la même partout, sans dépendre des polices du serveur.
 */
@Service
@RequiredArgsConstructor
public class ShareImageService {

    public static final int WIDTH = 1200;
    public static final int HEIGHT = 630;
    private static final int PHOTO_WIDTH = 1000;

    // Couleurs de la charte (tokens.css) : --ink, --terracotta, --ink-inverse, fond sable.
    private static final Color INK = new Color(0x1e1a16);
    private static final Color TERRACOTTA = new Color(0xb54a24);
    private static final Color SAND = new Color(0xfbf6ee);
    private static final Color MUTED = new Color(0x655b50);

    private static final Font DISPLAY = load("/fonts/Syne_700Bold.ttf");
    private static final Font BOLD = load("/fonts/Figtree_700Bold.ttf");
    private static final Font MEDIUM = load("/fonts/Figtree_500Medium.ttf");

    private final PublicListingService listings;
    private final FileStorage storage;
    private final SettingService settings;

    /** @return un PNG ; 404 si l'annonce n'est pas visible */
    public byte[] of(UUID listingId) {
        PublicListingService.Fiche fiche = listings.byId(listingId);
        var view = fiche.view();
        String price = priceLine(view.listing().getType(), view);
        String place = fiche.parking().cityName();
        BufferedImage photo = view.livePhotos().isEmpty()
                ? null
                : storage.publicImage(view.livePhotos().getFirst().getPublicId(), PHOTO_WIDTH)
                        .map(ShareImageService::decode)
                        .orElse(null);
        return render(
                view.listing().getTitle(),
                price,
                place,
                settings.getText("seo.site_name").orElse("ParkiMarket"),
                photo);
    }

    static byte[] render(String title, String price, String place, String siteName, BufferedImage photo) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setColor(SAND);
            g.fillRect(0, 0, WIDTH, HEIGHT);

            int textX = 56;
            int textWidth = WIDTH - 2 * textX;
            int photoHeight = 0;
            if (photo != null) {
                // La photo occupe le haut, rognée au centre, sans déformation.
                photoHeight = 340;
                double scale = Math.max((double) WIDTH / photo.getWidth(), (double) photoHeight / photo.getHeight());
                int w = (int) Math.ceil(photo.getWidth() * scale);
                int h = (int) Math.ceil(photo.getHeight() * scale);
                g.setClip(0, 0, WIDTH, photoHeight);
                g.drawImage(photo, (WIDTH - w) / 2, (photoHeight - h) / 2, w, h, null);
                g.setClip(null);
            }

            int y = photo == null ? 120 : photoHeight + 56;
            g.setColor(INK);
            g.setFont(DISPLAY.deriveFont(Font.BOLD, photo == null ? 64f : 44f));
            for (String line : wrap(g, title, textWidth, photo == null ? 3 : 1)) {
                y += g.getFontMetrics().getAscent();
                g.drawString(line, textX, y);
                y += g.getFontMetrics().getDescent() + 10;
            }

            g.setColor(MUTED);
            g.setFont(MEDIUM.deriveFont(30f));
            if (place != null && !place.isBlank()) {
                y += 8;
                g.drawString(place, textX, y + g.getFontMetrics().getAscent() - 8);
            }

            // Bandeau du bas : prix à gauche, nom de la plateforme à droite.
            int bandHeight = 92;
            g.setColor(TERRACOTTA);
            g.fillRect(0, HEIGHT - bandHeight, WIDTH, bandHeight);
            g.setColor(Color.WHITE);
            g.setFont(DISPLAY.deriveFont(Font.BOLD, 40f));
            int baseline = HEIGHT
                    - bandHeight
                    + (bandHeight
                                    + g.getFontMetrics().getAscent()
                                    - g.getFontMetrics().getDescent())
                            / 2;
            g.drawString(price, textX, baseline);
            g.setFont(BOLD.deriveFont(30f));
            int siteWidth = g.getFontMetrics().stringWidth(siteName);
            g.drawString(siteName, WIDTH - textX - siteWidth, baseline);
        } finally {
            g.dispose();
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", out);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return out.toByteArray();
    }

    /** Montants avec espaces insécables ; le prix par jour pour une location. */
    private String priceLine(ListingType type, ListingViews.View view) {
        if (type == ListingType.VENTE && view.sale() != null) {
            return amount(view.sale().getPrice());
        }
        return view.rental() == null ? "" : amount(view.rental().getPricePerDay()) + " / jour";
    }

    static String amount(long value) {
        return NumberFormat.getIntegerInstance(Locale.FRANCE).format(value).replace('\u202f', '\u00a0') + "\u00a0FCFA";
    }

    private static List<String> wrap(Graphics2D g, String text, int width, int maxLines) {
        List<String> lines = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String word : text.split("\\s+")) {
            String attempt = current.isEmpty() ? word : current + " " + word;
            if (g.getFontMetrics().stringWidth(attempt) <= width || current.isEmpty()) {
                current = new StringBuilder(attempt);
            } else {
                lines.add(current.toString());
                current = new StringBuilder(word);
            }
        }
        if (!current.isEmpty()) {
            lines.add(current.toString());
        }
        if (lines.size() > maxLines) {
            List<String> kept = new ArrayList<>(lines.subList(0, maxLines));
            String last = kept.get(maxLines - 1);
            while (!last.isEmpty() && g.getFontMetrics().stringWidth(last + "…") > width) {
                last = last.substring(0, last.length() - 1);
            }
            kept.set(maxLines - 1, last.stripTrailing() + "…");
            return kept;
        }
        while (lines.size() == 1 && g.getFontMetrics().stringWidth(lines.getFirst()) > width) {
            String only = lines.getFirst();
            lines.set(0, only.substring(0, only.length() - 2).stripTrailing() + "…");
        }
        return lines;
    }

    private static BufferedImage decode(byte[] bytes) {
        try {
            return ImageIO.read(new ByteArrayInputStream(bytes));
        } catch (IOException ex) {
            return null;
        }
    }

    private static Font load(String resource) {
        try (InputStream in = ShareImageService.class.getResourceAsStream(resource)) {
            return Font.createFont(Font.TRUETYPE_FONT, in);
        } catch (IOException | FontFormatException ex) {
            throw new IllegalStateException("Police introuvable : " + resource, ex);
        }
    }
}
