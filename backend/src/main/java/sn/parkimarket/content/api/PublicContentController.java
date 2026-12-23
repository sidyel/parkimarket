package sn.parkimarket.content.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.content.application.ContentPageService;

/** F-ADM-51, SEO-21 : lecture publique des pages publiées. */
@RestController
@RequestMapping("/api/v1/public/pages")
@RequiredArgsConstructor
@Tag(name = "Content")
public class PublicContentController {

    private final ContentPageService pages;

    @Schema(name = "PublicPageSummary")
    public record Summary(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String slug,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    allowableValues = {"LEGAL", "INFO", "GUIDE"})
            String kind,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String excerpt) {}

    @Schema(name = "PublicPage")
    public record Page(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String slug,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    allowableValues = {"LEGAL", "INFO", "GUIDE"})
            String kind,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "HTML déjà nettoyé (SEC-09)")
            String bodyHtml,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String excerpt,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant updatedAt) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listPublicPages", summary = "Pages publiées, guides compris")
    public List<Summary> list() {
        return pages.allPublished().stream()
                .map(page -> new Summary(page.slug(), page.kind().name(), page.title(), page.excerpt()))
                .toList();
    }

    @GetMapping(value = "/{slug}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getPublicPage", summary = "Une page publiée")
    public Page get(@PathVariable String slug) {
        return pages.published(slug)
                .map(page -> new Page(
                        page.slug(),
                        page.kind().name(),
                        page.title(),
                        page.bodyHtml(),
                        page.excerpt(),
                        page.updatedAt()))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Page introuvable."));
    }
}
