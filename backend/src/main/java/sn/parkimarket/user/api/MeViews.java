package sn.parkimarket.user.api;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.user.domain.User;

/** Le compte vu par son titulaire : sa photo, privée, a des adresses signées. */
@Component
@RequiredArgsConstructor
public class MeViews {

    private final ImageUrls images;

    public MeResponse of(User user) {
        return MeResponse.of(user, images.privateImage(user.getAvatarPublicId()));
    }
}
