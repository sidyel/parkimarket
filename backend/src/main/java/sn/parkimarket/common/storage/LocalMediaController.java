package sn.parkimarket.common.storage;

import io.swagger.v3.oas.annotations.Hidden;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Sert les images du stockage sur disque ; en production, Cloudinary les sert lui-même. */
@Hidden
@RestController
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local")
class LocalMediaController {

    private final LocalFileStorage storage;

    @GetMapping(LocalFileStorage.MEDIA_PATH)
    ResponseEntity<byte[]> image(
            @RequestParam String id, @RequestParam("w") int width, @RequestParam(required = false) String sig) {
        // Une image ne change jamais sous le même identifiant.
        CacheControl cache = CacheControl.maxAge(Duration.ofDays(365)).immutable();
        return storage.image(id, width, sig)
                .map(content -> ResponseEntity.ok()
                        .cacheControl(sig == null ? cache.cachePublic() : cache.cachePrivate())
                        .contentType(MediaType.IMAGE_JPEG)
                        .body(content))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
