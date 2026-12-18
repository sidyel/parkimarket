package sn.parkimarket.favorite.application;

import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.favorite.domain.Favorite;
import sn.parkimarket.favorite.infrastructure.FavoriteRepository;
import sn.parkimarket.listing.application.PublicListingService;

/** F-CLI-16 : mettre une annonce de côté. Ajouter deux fois ou retirer ce qui n'y est pas ne fait rien. */
@Service
@RequiredArgsConstructor
@Transactional
public class FavoriteService {

    private final FavoriteRepository favorites;
    private final PublicListingService listings;

    /** @param path chemin public de l'annonce */
    public record Item(UUID listingId, String title, String path) {}

    public void add(UUID userId, UUID listingId) {
        if (!listings.isVisibleListing(listingId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
        }
        if (!favorites.existsByUserIdAndListingId(userId, listingId)) {
            favorites.save(new Favorite(userId, listingId));
        }
    }

    public void remove(UUID userId, UUID listingId) {
        favorites.deleteByUserIdAndListingId(userId, listingId);
    }

    /** Les favoris encore en ligne, du plus récent au plus ancien. */
    @Transactional(readOnly = true)
    public List<Item> mine(UUID userId) {
        List<Favorite> found = favorites.findTop200ByUserIdOrderByCreatedAtDesc(userId);
        var titles = listings.titles(found.stream().map(Favorite::getListingId).toList());
        return found.stream()
                .filter(favorite -> listings.isVisibleListing(favorite.getListingId()))
                .map(favorite -> new Item(
                        favorite.getListingId(),
                        titles.get(favorite.getListingId()),
                        listings.pathOf(favorite.getListingId())))
                .toList();
    }

    @Transactional(readOnly = true)
    public boolean has(UUID userId, UUID listingId) {
        return favorites.existsByUserIdAndListingId(userId, listingId);
    }
}
