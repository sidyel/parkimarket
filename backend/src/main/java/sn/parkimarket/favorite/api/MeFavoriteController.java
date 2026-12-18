package sn.parkimarket.favorite.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.favorite.application.FavoriteService;

/** F-CLI-16 : mes favoris. */
@RestController
@RequestMapping("/api/v1/me/favorites")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeFavorites")
public class MeFavoriteController {

    private final FavoriteService favorites;

    @Schema(name = "FavoriteItem")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID listingId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Chemin public de l'annonce")
            String path) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyFavorites")
    public List<Response> list() {
        return favorites.mine(user()).stream()
                .map(item -> new Response(item.listingId(), item.title(), item.path()))
                .toList();
    }

    @PutMapping("/{listingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "addFavorite")
    public void add(@PathVariable UUID listingId) {
        favorites.add(user(), listingId);
    }

    @DeleteMapping("/{listingId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "removeFavorite")
    public void remove(@PathVariable UUID listingId) {
        favorites.remove(user(), listingId);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
