package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Size;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.SeoService;

/** SEO-03 : lecture publique (rendu des pages), modification réservée à l'administrateur. */
@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
@Tag(name = "Seo")
public class SeoController {

    private final SeoService seo;

    @Schema(name = "SeoConfig")
    public record Config(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String siteUrl,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String siteName,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Clés « page.title », « page.description »")
            Map<String, String> templates) {}

    @Schema(name = "SeoUpdate")
    public record Update(
            @Size(max = 200) String siteUrl, @Size(max = 80) String siteName, Map<String, String> templates) {}

    @GetMapping(value = "/public/seo", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getSeo")
    public Config get() {
        return of(seo.config());
    }

    @PutMapping(value = "/admin/seo", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(operationId = "updateSeo")
    public Config update(@RequestBody Update request, @Parameter(hidden = true) HttpServletRequest http) {
        return of(seo.update(
                request.siteUrl(),
                request.siteName(),
                request.templates() == null ? Map.of() : request.templates(),
                http.getRemoteAddr()));
    }

    private static Config of(SeoService.Config config) {
        return new Config(config.siteUrl(), config.siteName(), config.templates());
    }
}
