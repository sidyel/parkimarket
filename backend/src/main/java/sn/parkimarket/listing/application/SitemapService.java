package sn.parkimarket.listing.application;

import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SeoService;
import sn.parkimarket.common.text.Slugs;
import sn.parkimarket.content.application.ContentPageService;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository.SitemapRow;

/** SEO-05 : plan du site et robots.txt. Seules les pages visibles et utiles y figurent. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SitemapService {

    /** Espaces privés et formulaires : jamais indexés (SEO-05). */
    private static final List<String> BLOCKED = List.of(
            "/api",
            "/admin",
            "/espace",
            "/mon-compte",
            "/mes-etablissements",
            "/etablissements/demande",
            "/connexion",
            "/inscription",
            "/verification",
            "/mot-de-passe-oublie",
            "/changer-mot-de-passe");

    private final ListingSearchRepository repository;
    private final SeoService seo;
    private final ContentPageService content;
    private final sn.parkimarket.admin.application.SettingService settings;

    public String robots() {
        StringBuilder text = new StringBuilder("User-agent: *\n");
        BLOCKED.forEach(path -> text.append("Disallow: ").append(path).append('\n'));
        return text.append("\nSitemap: ")
                .append(seo.config().siteUrl())
                .append("/sitemap.xml\n")
                .toString();
    }

    public String sitemap() {
        String site = seo.config().siteUrl();
        StringBuilder xml = new StringBuilder("""
                <?xml version="1.0" encoding="UTF-8"?>
                <urlset xmlns="http://www.sitemaps.org/schemas/sitemap/0.9">
                """);
        for (String path : List.of("", "/location-voiture", "/voiture-a-vendre")) {
            entry(xml, site + path, null);
        }
        for (SitemapRow row : repository.sitemapCities()) {
            String base = row.type().equals("VENTE") ? "/voiture-a-vendre/" : "/location-voiture/";
            entry(xml, site + base + row.slug(), row.updatedAt());
        }
        // SEO-20 : seules les pages ville × catégorie assez fournies entrent dans le plan du site.
        int minimum = settings.getInt("seo.city_category.min_listings");
        for (var row : repository.landings()) {
            if (row.listings() >= minimum) {
                entry(xml, site + LandingService.path(row.type(), row.categorySlug(), row.citySlug()), row.updatedAt());
            }
        }
        for (SitemapRow row : repository.sitemapParkings()) {
            entry(xml, site + "/etablissement/" + row.slug(), row.updatedAt());
        }
        for (SitemapRow row : repository.sitemapListings()) {
            entry(xml, site + "/vehicule/" + Slugs.of(row.slug()) + "-" + row.code(), row.updatedAt());
        }
        for (ContentPageService.View page : content.allPublished()) {
            String base = page.kind() == sn.parkimarket.content.domain.ContentKind.GUIDE ? "/guides/" : "/";
            entry(xml, site + base + page.slug(), page.updatedAt());
        }
        return xml.append("</urlset>\n").toString();
    }

    private static void entry(StringBuilder xml, String location, Instant lastModified) {
        xml.append("  <url><loc>").append(escape(location)).append("</loc>");
        if (lastModified != null) {
            xml.append("<lastmod>").append(lastModified).append("</lastmod>");
        }
        xml.append("</url>\n");
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
