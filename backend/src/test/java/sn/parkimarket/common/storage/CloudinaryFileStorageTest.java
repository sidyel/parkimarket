package sn.parkimarket.common.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.cloudinary.Cloudinary;
import com.cloudinary.Uploader;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

/** Aucun appel à Cloudinary : l'envoi est simulé, les adresses sont calculées sur place. */
class CloudinaryFileStorageTest {

    private final Clock clock = Clock.fixed(Instant.parse("2026-12-14T10:00:00Z"), ZoneOffset.UTC);
    private final Cloudinary cloudinary = spy(new Cloudinary("cloudinary://key:secret@demo"));
    private final Uploader uploader = mock(Uploader.class);
    private final AtomicReference<URI> fetched = new AtomicReference<>();
    private final CloudinaryFileStorage storage = new CloudinaryFileStorage(
            cloudinary,
            link -> {
                fetched.set(link);
                return new byte[] {1};
            },
            clock);

    @Test
    @SuppressWarnings("unchecked")
    void sec06_uploadsDocumentsAsAuthenticatedUnderARandomName() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        String folder = Folders.establishmentDocuments(UUID.randomUUID());

        String id = storage.upload(folder, new byte[] {1}, FileType.PDF, Visibility.PRIVATE);

        ArgumentCaptor<Map<String, Object>> options = ArgumentCaptor.forClass(Map.class);
        verify(uploader).upload(any(), options.capture());
        assertThat(id).startsWith("parkimarket/" + folder + "/");
        assertThat(options.getValue())
                .containsEntry("public_id", id)
                .containsEntry("type", "authenticated")
                .containsEntry("asset_folder", "parkimarket/" + folder);
    }

    @Test
    void ux21_buildsSizedAddressesSignedOnlyForPrivateImages() {
        String id = "parkimarket/avatars/" + UUID.randomUUID();

        assertThat(storage.imageUrl(id, 400, Visibility.PUBLIC))
                .startsWith("https://res.cloudinary.com/demo/image/upload/")
                .contains("c_limit", "f_auto", "w_400")
                .doesNotContain("s--");
        assertThat(storage.imageUrl(id, 1000, Visibility.PRIVATE))
                .contains("/image/authenticated/s--", "w_1000")
                .doesNotContain("secret");
    }

    @Test
    void sec06_downloadsADocumentThroughAShortLivedLink() {
        String id = Folders.newId(Folders.establishmentDocuments(UUID.randomUUID()));

        storage.download(id, FileType.PDF, Duration.ofSeconds(60));

        long expiry = clock.instant().plusSeconds(60).getEpochSecond();
        assertThat(fetched.get().toString())
                .contains("type=authenticated", "format=pdf", "expires_at=" + expiry, "signature=");
    }

    @Test
    void sec06_removesAFileAndItsCopies() throws Exception {
        when(cloudinary.uploader()).thenReturn(uploader);
        String id = Folders.newId(Folders.AVATARS);

        storage.delete(id, FileType.JPEG, Visibility.PRIVATE);

        verify(uploader).destroy(eq(id), anyMap());
    }

    @Test
    void sec06_refusesAnIdentifierOutsideTheTree() {
        assertThatThrownBy(() -> storage.delete("../secrets", FileType.JPEG, Visibility.PUBLIC))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
