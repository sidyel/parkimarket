package sn.parkimarket.common.storage;

import com.cloudinary.Cloudinary;
import com.cloudinary.Transformation;
import com.cloudinary.utils.ObjectUtils;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.function.Function;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Stockage de production. Les images publiques sont en mode {@code upload}, tout le reste en mode
 * {@code authenticated}. Les documents ne sont jamais donnés au navigateur : l'API les récupère par un
 * lien signé à durée courte.
 */
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "cloudinary")
class CloudinaryFileStorage implements FileStorage {

    private static final String IMAGE = "image";

    private final Cloudinary cloudinary;
    private final Function<URI, byte[]> fetcher;
    private final Clock clock;

    @Autowired
    CloudinaryFileStorage(@Value("${app.storage.cloudinary-url:}") String url, Clock clock) {
        this(client(url), CloudinaryFileStorage::fetch, clock);
    }

    CloudinaryFileStorage(Cloudinary cloudinary, Function<URI, byte[]> fetcher, Clock clock) {
        this.cloudinary = cloudinary;
        this.fetcher = fetcher;
        this.clock = clock;
    }

    private static Cloudinary client(String url) {
        if (url.isBlank()) {
            throw new IllegalStateException("CLOUDINARY_URL est obligatoire avec STORAGE_PROVIDER=cloudinary");
        }
        return new Cloudinary(url);
    }

    @Override
    public String upload(String folder, byte[] content, FileType type, Visibility visibility) {
        String id = Folders.newId(folder);
        try {
            cloudinary
                    .uploader()
                    .upload(
                            content,
                            ObjectUtils.asMap(
                                    "public_id",
                                    id,
                                    // Range aussi le fichier dans la médiathèque (dossiers dynamiques).
                                    "asset_folder",
                                    id.substring(0, id.lastIndexOf('/')),
                                    "resource_type",
                                    IMAGE,
                                    "type",
                                    deliveryType(visibility),
                                    "overwrite",
                                    false));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
        return id;
    }

    @Override
    public byte[] download(String id, FileType type, Duration linkValidity) {
        try {
            String link = cloudinary.privateDownload(
                    Folders.requireValid(id),
                    type.getExtension(),
                    ObjectUtils.asMap(
                            "resource_type", IMAGE,
                            "type", deliveryType(Visibility.PRIVATE),
                            "expires_at", clock.instant().plus(linkValidity).getEpochSecond()));
            return fetcher.apply(URI.create(link));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } catch (RuntimeException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Lien signé refusé", ex);
        }
    }

    @Override
    public void delete(String id, FileType type, Visibility visibility) {
        try {
            cloudinary
                    .uploader()
                    .destroy(
                            Folders.requireValid(id),
                            ObjectUtils.asMap(
                                    "resource_type", IMAGE, "type", deliveryType(visibility), "invalidate", true));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public String imageUrl(String id, int width, Visibility visibility) {
        return cloudinary
                .url()
                .secure(true)
                .resourceType(IMAGE)
                .type(deliveryType(visibility))
                .signed(visibility == Visibility.PRIVATE)
                .transformation(new Transformation<>()
                        .width(width)
                        .crop("limit")
                        .quality("auto")
                        .fetchFormat("auto"))
                .generate(id);
    }

    @Override
    public java.util.Optional<byte[]> publicImage(String id, int width) {
        try {
            return java.util.Optional.of(fetcher.apply(URI.create(imageUrl(id, width, Visibility.PUBLIC))));
        } catch (RuntimeException ex) {
            return java.util.Optional.empty();
        }
    }

    private static String deliveryType(Visibility visibility) {
        return visibility == Visibility.PUBLIC ? "upload" : "authenticated";
    }

    private static byte[] fetch(URI link) {
        // L'adresse contient la signature : elle n'est jamais écrite dans les journaux.
        try (HttpClient http =
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
            HttpResponse<byte[]> response = http.send(
                    HttpRequest.newBuilder(link).timeout(Duration.ofSeconds(30)).build(),
                    HttpResponse.BodyHandlers.ofByteArray());
            if (response.statusCode() != 200) {
                throw new IllegalStateException("Cloudinary a répondu " + response.statusCode());
            }
            return response.body();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }
}
