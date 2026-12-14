package sn.parkimarket.common.storage;

import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Seul endroit qui construit les adresses d'images, pour les pages et leurs {@code srcset}. */
@Component
@RequiredArgsConstructor
public class ImageUrls {

    /** UX-21. */
    public static final List<Integer> WIDTHS = List.of(400, 1000, 1600);

    private final FileStorage storage;

    /** @return {@code null} s'il n'y a pas d'image */
    public ImageSet publicImage(String id) {
        return of(id, Visibility.PUBLIC);
    }

    /** Adresses signées : à ne remettre qu'aux personnes autorisées. */
    public ImageSet privateImage(String id) {
        return of(id, Visibility.PRIVATE);
    }

    private ImageSet of(String id, Visibility visibility) {
        if (id == null) {
            return null;
        }
        return new ImageSet(
                storage.imageUrl(id, WIDTHS.getFirst(), visibility),
                WIDTHS.stream()
                        .map(width -> storage.imageUrl(id, width, visibility) + " " + width + "w")
                        .collect(Collectors.joining(", ")));
    }
}
