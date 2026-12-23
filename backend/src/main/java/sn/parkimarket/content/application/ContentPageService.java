package sn.parkimarket.content.application;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.text.Slugs;
import sn.parkimarket.content.domain.ContentKind;
import sn.parkimarket.content.domain.ContentPage;
import sn.parkimarket.content.domain.ContentPageRevision;
import sn.parkimarket.content.infrastructure.ContentPageRepository;
import sn.parkimarket.content.infrastructure.ContentPageRevisionRepository;

/** F-ADM-51, SEO-21 : pages de contenu éditées par l'administrateur, lues par tous une fois publiées. */
@Service
@RequiredArgsConstructor
@Transactional
public class ContentPageService {

    public static final String TERMS_SLUG = "cgu";
    public static final String SLUG_TAKEN = "SLUG_TAKEN";
    public static final String SLUG_INVALID = "SLUG_INVALID";
    private static final int EXCERPT = 155;

    private final ContentPageRepository pages;
    private final ContentPageRevisionRepository revisions;
    private final AuditService audit;
    private final Clock clock;

    public record View(
            UUID id,
            String slug,
            ContentKind kind,
            String title,
            String body,
            String bodyHtml,
            String excerpt,
            boolean published,
            int revision,
            java.time.Instant updatedAt) {}

    @Transactional(readOnly = true)
    public Optional<View> published(String slug) {
        return pages.findBySlugAndPublishedTrue(slug).map(ContentPageService::view);
    }

    @Transactional(readOnly = true)
    public List<View> allPublished() {
        return pages.findByPublishedTrueOrderByTitle().stream()
                .map(ContentPageService::view)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<View> all() {
        return pages.findAllByOrderByKindAscTitleAsc().stream()
                .map(ContentPageService::view)
                .toList();
    }

    @Transactional(readOnly = true)
    public View get(UUID id) {
        return view(find(id));
    }

    /** Révision publiée des CGU : celle que l'inscription fait accepter ; vide tant qu'elles ne sont pas publiées. */
    @Transactional(readOnly = true)
    public Optional<Integer> currentTermsRevision() {
        return pages.findBySlugAndPublishedTrue(TERMS_SLUG).map(ContentPage::getRevision);
    }

    /** Seuls les guides se créent ; les six pages du cahier des charges existent déjà. */
    public View createGuide(String title, String slug, String body, boolean published, String ip) {
        String wanted = Slugs.of(slug == null || slug.isBlank() ? title : slug);
        if (wanted.isEmpty() || wanted.length() > 80) {
            throw new ApiException(HttpStatus.BAD_REQUEST, SLUG_INVALID, "L'adresse de la page n'est pas valide.");
        }
        if (pages.existsBySlug(wanted)) {
            throw new ApiException(HttpStatus.CONFLICT, SLUG_TAKEN, "Une page utilise déjà cette adresse.");
        }
        ContentPage page = new ContentPage(wanted, ContentKind.GUIDE, title.strip(), ContentRenderer.clean(body));
        page.edit(page.getTitle(), page.getBody(), published, clock.instant());
        ContentPage saved = pages.saveAndFlush(page);
        revisions.save(new ContentPageRevision(saved));
        audit.record("CONTENT_PAGE_CREATED", "CONTENT_PAGE", saved.getId(), Map.of(), snapshot(saved), ip);
        return view(saved);
    }

    public View update(UUID id, String title, String body, boolean published, String ip) {
        ContentPage page = pages.findById(id).orElseThrow(ContentPageService::notFound);
        Map<String, Object> before = snapshot(page);
        boolean changed = page.edit(title.strip(), ContentRenderer.clean(body), published, clock.instant());
        pages.saveAndFlush(page);
        if (changed) {
            revisions.save(new ContentPageRevision(page));
        }
        audit.record("CONTENT_PAGE_UPDATED", "CONTENT_PAGE", page.getId(), before, snapshot(page), ip);
        return view(page);
    }

    private ContentPage find(UUID id) {
        return pages.findById(id).orElseThrow(ContentPageService::notFound);
    }

    private static Map<String, Object> snapshot(ContentPage page) {
        return Map.of("slug", page.getSlug(), "published", page.isPublished(), "revision", page.getRevision());
    }

    private static View view(ContentPage page) {
        return new View(
                page.getId(),
                page.getSlug(),
                page.getKind(),
                page.getTitle(),
                page.getBody(),
                ContentRenderer.html(page.getBody()),
                ContentRenderer.excerpt(page.getBody(), EXCERPT),
                page.isPublished(),
                page.getRevision(),
                page.getUpdatedAt());
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "Page introuvable.");
    }
}
