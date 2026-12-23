package sn.parkimarket.content.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.content.application.ContentPageService;

/** F-ADM-51 : l'administrateur écrit les pages de contenu et les guides (SEC-02). */
@RestController
@RequestMapping("/api/v1/admin/pages")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "Content")
public class AdminContentController {

    private final ContentPageService pages;

    @Schema(name = "AdminPage")
    public record Page(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String slug,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    allowableValues = {"LEGAL", "INFO", "GUIDE"})
            String kind,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String body,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean published,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            int revision,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant updatedAt) {

        static Page of(ContentPageService.View view) {
            return new Page(
                    view.id(),
                    view.slug(),
                    view.kind().name(),
                    view.title(),
                    view.body(),
                    view.published(),
                    view.revision(),
                    view.updatedAt());
        }
    }

    @Schema(name = "PageUpdate")
    public record Update(
            @NotBlank @Size(max = 160) String title,
            @Size(max = 100_000) String body,
            boolean published) {}

    @Schema(name = "GuideCreation")
    public record Creation(
            @NotBlank @Size(max = 160) String title,
            @Size(max = 80) String slug,
            @Size(max = 100_000) String body,
            boolean published) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listAdminPages")
    public List<Page> list() {
        return pages.all().stream().map(Page::of).toList();
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getAdminPage")
    public Page get(@PathVariable UUID id) {
        return Page.of(pages.get(id));
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createGuide", summary = "Nouveau guide (SEO-21)")
    public Page create(@Valid @RequestBody Creation request, @Parameter(hidden = true) HttpServletRequest http) {
        return Page.of(pages.createGuide(
                request.title(),
                request.slug(),
                request.body() == null ? "" : request.body(),
                request.published(),
                http.getRemoteAddr()));
    }

    @PutMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateAdminPage")
    public Page update(
            @PathVariable UUID id,
            @Valid @RequestBody Update request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return Page.of(pages.update(
                id,
                request.title(),
                request.body() == null ? "" : request.body(),
                request.published(),
                http.getRemoteAddr()));
    }
}
