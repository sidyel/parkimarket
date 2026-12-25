package sn.parkimarket.listing.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.listing.application.ShareLinkService;

/** MKT-15 : liens UTM prêts à copier, dans l'espace de l'établissement. */
@RestController
@RequestMapping("/api/v1/owner/parkings/{pid}/share-links")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerShareLinks")
public class OwnerShareLinkController {

    private final ShareLinkService links;

    @Schema(name = "ShareLink")
    public record Link(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String channel,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String label,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String url) {}

    @Schema(name = "ShareLinksOfListing")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID listingId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Link> links) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listShareLinks")
    public List<Response> list(@PathVariable UUID pid) {
        return links.of(CurrentUser.id().orElseThrow(), pid).stream()
                .map(item -> new Response(
                        item.listingId(),
                        item.title(),
                        item.links().stream()
                                .map(link -> new Link(link.channel(), link.label(), link.url()))
                                .toList()))
                .toList();
    }
}
