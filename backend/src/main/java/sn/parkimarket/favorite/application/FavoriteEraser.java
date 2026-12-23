package sn.parkimarket.favorite.application;

import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.favorite.infrastructure.FavoriteRepository;
import sn.parkimarket.user.application.AccountEraser;

/** F-CLI-06 : les favoris d'un compte supprimé disparaissent. */
@Component
@RequiredArgsConstructor
@Transactional
class FavoriteEraser implements AccountEraser {

    private final FavoriteRepository favorites;

    @Override
    public void erase(UUID userId) {
        favorites.deleteByUserId(userId);
    }
}
