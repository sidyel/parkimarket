package sn.parkimarket.listing.application;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;

/**
 * MKT-15 : liens prêts à copier pour les publications Facebook, Instagram et les statuts WhatsApp d'un établissement.
 * Chaque lien porte {@code utm_source}, {@code utm_medium} et {@code utm_campaign} : la source et la campagne sont
 * retrouvées sur la réservation (voir le suivi des visites). Les canaux et le début du nom de campagne viennent des
 * réglages ; seules les annonces en ligne ont des liens.
 */
@Service
@RequiredArgsConstructor
public class ShareLinkService {

    private final ListingService listings;
    private final SettingService settings;

    /**
     * @param channel la source (facebook, instagram, whatsapp…), aussi la clé du canal
     * @param label le nom montré à l'établissement
     */
    public record Link(String channel, String label, String url) {}

    public record ListingLinks(UUID listingId, String title, List<Link> links) {}

    @Transactional(readOnly = true)
    public List<ListingLinks> of(UUID ownerId, UUID parkingId) {
        String site = settings.getText("seo.site_url").orElse("");
        String prefix = settings.getText("marketing.utm_campaign_prefix").orElse("annonce");
        List<String[]> channels = settings.getStringList("marketing.utm_channels").stream()
                .map(line -> line.split("\\|", 3))
                .filter(parts -> parts.length == 3 && !parts[0].isBlank())
                .toList();
        List<ListingLinks> result = new ArrayList<>();
        for (ListingViews.View view : listings.list(ownerId, parkingId)) {
            if (!view.visible()) {
                continue;
            }
            String campaign = prefix + "-" + view.listing().getShortCode().toLowerCase(java.util.Locale.ROOT);
            List<Link> links = channels.stream()
                    .map(parts -> new Link(
                            parts[0].strip(),
                            parts[2].strip(),
                            site + view.path()
                                    + "?utm_source=" + encode(parts[0].strip())
                                    + "&utm_medium=" + encode(parts[1].strip())
                                    + "&utm_campaign=" + encode(campaign)))
                    .toList();
            result.add(new ListingLinks(view.listing().getId(), view.listing().getTitle(), links));
        }
        return result;
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
