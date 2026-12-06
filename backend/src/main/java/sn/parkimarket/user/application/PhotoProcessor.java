package sn.parkimarket.user.application;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.user.domain.ExifOrientation;
import sn.parkimarket.user.domain.ImageType;

/**
 * SEC-06 : vérifie une photo sur son contenu puis la réencode. Le fichier conservé ne garde aucune
 * métadonnée (position GPS comprise) ni rien de ce qui aurait été ajouté après l'image.
 */
@Component
@RequiredArgsConstructor
class PhotoProcessor {

    static final String MAX_BYTES = "files.photo.max_bytes";
    static final String MAX_PIXELS = "files.photo.max_pixels";
    static final String MAX_SIDE = "files.avatar.max_side";

    private final SettingService settings;

    record Photo(ImageType type, byte[] content) {}

    Photo process(byte[] original) {
        if (original.length > settings.getInt(MAX_BYTES)) {
            throw tooLarge("Cette photo est trop lourde.");
        }
        ImageType type = ImageType.detect(original).orElseThrow(PhotoProcessor::unsupported);
        BufferedImage image = decode(original, type);
        int orientation = type == ImageType.JPEG ? ExifOrientation.of(original) : ExifOrientation.NORMAL;
        return new Photo(type, encode(redraw(image, orientation, settings.getInt(MAX_SIDE), type), type));
    }

    private BufferedImage decode(byte[] content, ImageType type) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            ImageReader reader =
                    ImageIO.getImageReadersByFormatName(type.formatName()).next();
            try {
                reader.setInput(input);
                // Dimensions lues avant le décodage : une petite image piégée peut en annoncer
                // d'énormes et épuiser la mémoire.
                if ((long) reader.getWidth(0) * reader.getHeight(0) > settings.getInt(MAX_PIXELS)) {
                    throw tooLarge("Les dimensions de cette photo sont trop grandes.");
                }
                return reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (ApiException refusal) {
            throw refusal;
        } catch (IOException | RuntimeException ex) {
            // Fichier abîmé : le décodeur signale l'erreur de bien des manières.
            throw unsupported();
        }
    }

    /** Applique l'orientation et réduit au plus grand côté autorisé. */
    private static BufferedImage redraw(BufferedImage source, int orientation, int maxSide, ImageType type) {
        int width = source.getWidth();
        int height = source.getHeight();
        boolean turned = orientation >= 5;
        double scale = Math.min(1.0, (double) maxSide / Math.max(width, height));
        int targetWidth = Math.max(1, (int) Math.round((turned ? height : width) * scale));
        int targetHeight = Math.max(1, (int) Math.round((turned ? width : height) * scale));
        BufferedImage target = new BufferedImage(
                targetWidth,
                targetHeight,
                type == ImageType.PNG ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
        AffineTransform transform = AffineTransform.getScaleInstance(scale, scale);
        transform.concatenate(orient(orientation, width, height));
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, transform, null);
        } finally {
            graphics.dispose();
        }
        return target;
    }

    private static AffineTransform orient(int orientation, int width, int height) {
        return switch (orientation) {
            case 2 -> new AffineTransform(-1, 0, 0, 1, width, 0);
            case 3 -> new AffineTransform(-1, 0, 0, -1, width, height);
            case 4 -> new AffineTransform(1, 0, 0, -1, 0, height);
            case 5 -> new AffineTransform(0, 1, 1, 0, 0, 0);
            case 6 -> new AffineTransform(0, 1, -1, 0, height, 0);
            case 7 -> new AffineTransform(0, -1, -1, 0, height, width);
            case 8 -> new AffineTransform(0, -1, 1, 0, 0, width);
            default -> new AffineTransform();
        };
    }

    private static byte[] encode(BufferedImage image, ImageType type) {
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(image, type.formatName(), output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static ApiException tooLarge(String detail) {
        return new ApiException(HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE, detail);
    }

    private static ApiException unsupported() {
        return new ApiException(
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                ProfileService.UNSUPPORTED_PHOTO,
                "Choisissez une photo au format JPEG ou PNG.");
    }
}
