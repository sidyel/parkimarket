package sn.parkimarket.user.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.user.domain.ImageType;

class PhotoProcessorTest {

    private final SettingService settings = mock(SettingService.class);
    private final PhotoProcessor processor = new PhotoProcessor(settings);

    @BeforeEach
    void limits() {
        when(settings.getInt(PhotoProcessor.MAX_BYTES)).thenReturn(1_000_000);
        when(settings.getInt(PhotoProcessor.MAX_PIXELS)).thenReturn(1_000_000);
        when(settings.getInt(PhotoProcessor.MAX_SIDE)).thenReturn(100);
    }

    @Test
    void sec06_removesMetadataAndAppliesTheCameraOrientation() {
        byte[] original = TestImages.jpegWithExif(80, 40, 6, "GPS-14.69,-17.44");

        PhotoProcessor.Photo photo = processor.process(original);

        assertThat(new String(photo.content(), StandardCharsets.ISO_8859_1)).doesNotContain("GPS-", "Exif");
        BufferedImage image = TestImages.read(photo.content());
        assertThat(image.getWidth()).isEqualTo(40);
        assertThat(image.getHeight()).isEqualTo(80);
        // Quart de tour : la moitié gauche passe en haut.
        assertThat(TestImages.isRed(image, 20, 10)).isTrue();
        assertThat(TestImages.isRed(image, 20, 70)).isFalse();
    }

    /** Pour chaque orientation : un point qui doit être rouge une fois l'image redressée. */
    @ParameterizedTest
    @CsvSource({
        "1, 80, 40, 10, 20",
        "2, 80, 40, 70, 20",
        "3, 80, 40, 70, 20",
        "4, 80, 40, 10, 20",
        "5, 40, 80, 20, 10",
        "6, 40, 80, 20, 10",
        "7, 40, 80, 20, 70",
        "8, 40, 80, 20, 70"
    })
    void sec06_straightensEveryOrientation(int orientation, int width, int height, int redX, int redY) {
        BufferedImage image = TestImages.read(processor
                .process(TestImages.jpegWithExif(80, 40, orientation, ""))
                .content());

        assertThat(image.getWidth()).isEqualTo(width);
        assertThat(image.getHeight()).isEqualTo(height);
        assertThat(TestImages.isRed(image, redX, redY)).isTrue();
        assertThat(TestImages.isRed(image, width - 1 - redX, height - 1 - redY)).isFalse();
    }

    @Test
    void fCli04_shrinksALargePhoto() {
        PhotoProcessor.Photo photo = processor.process(TestImages.png(400, 200));

        assertThat(photo.type()).isEqualTo(ImageType.PNG);
        assertThat(TestImages.read(photo.content()).getWidth()).isEqualTo(100);
        assertThat(TestImages.read(photo.content()).getHeight()).isEqualTo(50);
    }

    @Test
    void sec06_dropsWhatFollowsTheImage() {
        byte[] image = TestImages.png(20, 20);
        byte[] script = "<script>alert(1)</script>".getBytes(StandardCharsets.US_ASCII);
        byte[] polyglot = Arrays.copyOf(image, image.length + script.length);
        System.arraycopy(script, 0, polyglot, image.length, script.length);

        assertThat(new String(processor.process(polyglot).content(), StandardCharsets.ISO_8859_1))
                .doesNotContain("<script>");
    }

    @Test
    void sec06_judgesTheContentNotTheName() {
        assertRefused("GIF89a......".getBytes(StandardCharsets.US_ASCII), "UNSUPPORTED_PHOTO");
        assertRefused("<html></html>".getBytes(StandardCharsets.US_ASCII), "UNSUPPORTED_PHOTO");
        assertRefused(Arrays.copyOf(TestImages.png(20, 20), 20), "UNSUPPORTED_PHOTO");
        assertRefused(new byte[0], "UNSUPPORTED_PHOTO");
    }

    @Test
    void sec06_refusesAPhotoTooHeavyOrTooLarge() {
        when(settings.getInt(PhotoProcessor.MAX_PIXELS)).thenReturn(399);
        assertRefused(TestImages.png(20, 20), "FILE_TOO_LARGE");

        when(settings.getInt(PhotoProcessor.MAX_BYTES)).thenReturn(10);
        assertRefused(TestImages.png(2, 2), "FILE_TOO_LARGE");
    }

    private void assertRefused(byte[] content, String code) {
        assertThatThrownBy(() -> processor.process(content))
                .isInstanceOfSatisfying(
                        ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
    }
}
