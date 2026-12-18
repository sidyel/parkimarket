package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.listing.application.SitemapService;

/** SEO-05 : relayés tels quels par le site, qui les sert à la racine. */
@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
@Tag(name = "PublicSeoFiles")
public class SeoFilesController {

    private final SitemapService sitemap;
    private final sn.parkimarket.listing.application.MetaFeedService metaFeed;

    @GetMapping(value = "/sitemap.xml", produces = "application/xml;charset=UTF-8")
    @Operation(operationId = "getSitemap")
    public String sitemap() {
        return sitemap.sitemap();
    }

    @GetMapping(value = "/feeds/meta-vehicles.xml", produces = "application/xml;charset=UTF-8")
    @Operation(operationId = "getMetaFeed", summary = "MKT-12 : flux catalogue des véhicules pour Meta")
    public String metaFeed() {
        return metaFeed.feed();
    }

    @GetMapping(value = "/robots.txt", produces = "text/plain;charset=UTF-8")
    @Operation(operationId = "getRobots")
    public String robots() {
        return sitemap.robots();
    }
}
