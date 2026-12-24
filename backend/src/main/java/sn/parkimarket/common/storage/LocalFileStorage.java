package sn.parkimarket.common.storage;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Fichiers sur disque, pour le développement et les tests : même arborescence que chez Cloudinary.
 * Les originaux sont à part ; chaque image est redimensionnée en JPEG à l'envoi, dans un dossier
 * public ou privé. Les adresses des images privées sont signées, avec une clé propre au processus.
 */
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local")
class LocalFileStorage implements FileStorage {

    static final String MEDIA_PATH = "/api/v1/public/media";

    private final Path root;
    private final byte[] signingKey = new byte[32];

    LocalFileStorage(@Value("${app.storage.local-path}") Path root) {
        this.root = root;
        new SecureRandom().nextBytes(signingKey);
    }

    @Override
    public String upload(String folder, byte[] content, FileType type, Visibility visibility) {
        String id = Folders.newId(folder);
        write(original(id, type), content);
        if (type != FileType.PDF) {
            BufferedImage image = read(content);
            ImageUrls.WIDTHS.forEach(width -> write(derived(id, width, visibility), resize(image, width)));
        }
        return id;
    }

    @Override
    public byte[] download(String id, FileType type, Duration linkValidity) {
        try {
            return Files.readAllBytes(original(Folders.requireValid(id), type));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public void delete(String id, FileType type, Visibility visibility) {
        Folders.requireValid(id);
        try {
            Files.deleteIfExists(original(id, type));
            for (int width : ImageUrls.WIDTHS) {
                Files.deleteIfExists(derived(id, width, visibility));
            }
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public String imageUrl(String id, int width, Visibility visibility) {
        String url = MEDIA_PATH + "?id=" + URLEncoder.encode(id, StandardCharsets.UTF_8) + "&w=" + width;
        return visibility == Visibility.PUBLIC ? url : url + "&sig=" + sign(id, width);
    }

    @Override
    public Optional<byte[]> publicImage(String id, int width) {
        return image(id, width, null);
    }

    /** Image redimensionnée ; sans signature juste, seuls les fichiers publics sont lus. */
    Optional<byte[]> image(String id, int width, String signature) {
        if (!Folders.isValid(id) || !ImageUrls.WIDTHS.contains(width)) {
            return Optional.empty();
        }
        Visibility visibility = signature == null ? Visibility.PUBLIC : Visibility.PRIVATE;
        if (signature != null
                && !MessageDigest.isEqual(
                        sign(id, width).getBytes(StandardCharsets.US_ASCII),
                        signature.getBytes(StandardCharsets.US_ASCII))) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readAllBytes(derived(id, width, visibility)));
        } catch (NoSuchFileException ex) {
            return Optional.empty();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private Path original(String id, FileType type) {
        return root.resolve("originals").resolve(id + "." + type.getExtension());
    }

    private Path derived(String id, int width, Visibility visibility) {
        String directory = visibility == Visibility.PUBLIC ? "public" : "private";
        return root.resolve(directory).resolve(id + "_" + width + ".jpg");
    }

    private String sign(String id, int width) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(signingKey, "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal((id + "|" + width).getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static void write(Path file, byte[] content) {
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, content);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static BufferedImage read(byte[] content) {
        try {
            return ImageIO.read(new ByteArrayInputStream(content));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Réduit à la largeur voulue, sans jamais agrandir ; le fond transparent devient blanc. */
    private static byte[] resize(BufferedImage source, int width) {
        double scale = Math.min(1.0, (double) width / source.getWidth());
        int targetWidth = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int targetHeight = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage target = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = target.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(source, 0, 0, targetWidth, targetHeight, Color.WHITE, null);
        } finally {
            graphics.dispose();
        }
        try (ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            ImageIO.write(target, "jpeg", output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }
}
