package sn.parkimarket.listing.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SeoService;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.listing.domain.Listing;
import sn.parkimarket.listing.domain.VehicleCondition;
import sn.parkimarket.listing.infrastructure.ListingRepository;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository;

/**
 * MKT-12 : flux catalogue des véhicules pour Meta (RSS 2.0 avec l'espace de noms Google, accepté par le catalogue). Seules
 * les annonces visibles y figurent ; le prix est en XOF, celui du jour pour une location.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MetaFeedService {

    private final ListingSearchRepository search;
    private final ListingRepository listings;
    private final ListingViews views;
    private final SeoService seo;
    private final ImageUrls images;

    public String feed() {
        String site = seo.config().siteUrl();
        StringBuilder xml = new StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n"
                + "<rss version=\"2.0\" xmlns:g=\"http://base.google.com/ns/1.0\">\n<channel>\n");
        tag(xml, "title", seo.config().siteName());
        tag(xml, "link", site);
        tag(xml, "description", seo.config().siteName());
        for (UUID id : search.visibleIds()) {
            listings.findByIdAndDeletedAtIsNull(id).ifPresent(listing -> item(xml, site, listing));
        }
        return xml.append("</channel>\n</rss>\n").toString();
    }

    private void item(StringBuilder xml, String site, Listing listing) {
        var view = views.of(listing);
        var vehicle = view.vehicle();
        long price = view.sale() != null
                ? view.sale().getPrice()
                : view.rental() == null ? 0 : view.rental().getPricePerDay();
        if (price <= 0) {
            return;
        }
        xml.append("<item>\n");
        tag(xml, "g:id", listing.getShortCode());
        tag(xml, "g:title", listing.getTitle());
        tag(
                xml,
                "g:description",
                listing.getDescription() == null || listing.getDescription().isBlank()
                        ? listing.getTitle()
                        : listing.getDescription());
        tag(xml, "g:link", site + view.path());
        if (!view.livePhotos().isEmpty()) {
            var image = images.publicImage(view.livePhotos().getFirst().getPublicId());
            tag(xml, "g:image_link", absolute(site, image.src()));
        }
        tag(xml, "g:price", price + " XOF");
        tag(xml, "g:availability", "in stock");
        boolean isNew = view.sale() != null && view.sale().getCondition() == VehicleCondition.NEUF;
        tag(xml, "g:condition", isNew ? "new" : "used");
        tag(xml, "g:brand", vehicle.brandName());
        tag(xml, "g:model", vehicle.modelName());
        var car = vehicle.vehicle();
        if (car.getYear() != null) {
            tag(xml, "g:year", String.valueOf(car.getYear()));
        }
        if (car.getMileage() != null) {
            tag(xml, "g:mileage", car.getMileage() + " km");
        }
        if (car.getFuel() != null) {
            tag(xml, "g:fuel_type", car.getFuel().name());
        }
        if (car.getGearbox() != null) {
            tag(xml, "g:transmission", car.getGearbox().name());
        }
        tag(xml, "g:city", view.parking().cityName());
        tag(xml, "g:offer_type", view.sale() != null ? "SALE" : "RENTAL");
        xml.append("</item>\n");
    }

    private static String absolute(String site, String url) {
        return url.startsWith("http") ? url : site + url;
    }

    private static void tag(StringBuilder xml, String name, String value) {
        if (value == null || value.isBlank()) {
            return;
        }
        xml.append('<')
                .append(name)
                .append('>')
                .append(escape(value))
                .append("</")
                .append(name)
                .append(">\n");
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
