package sn.parkimarket.common.image;

import java.util.Arrays;
import java.util.Optional;

/** Formats de photo acceptés, reconnus à leur contenu et non à leur nom (SEC-06). */
public enum ImageType {
    JPEG("jpg", "jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}),
    PNG("png", "png", new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n'});

    private final String extension;
    private final String formatName;
    private final byte[] signature;

    ImageType(String extension, String formatName, byte[] signature) {
        this.extension = extension;
        this.formatName = formatName;
        this.signature = signature;
    }

    public static Optional<ImageType> detect(byte[] content) {
        return Arrays.stream(values()).filter(type -> type.matches(content)).findFirst();
    }

    public String extension() {
        return extension;
    }

    /** Nom du format pour {@code javax.imageio}. */
    public String formatName() {
        return formatName;
    }

    private boolean matches(byte[] content) {
        return content.length > signature.length
                && Arrays.equals(content, 0, signature.length, signature, 0, signature.length);
    }
}
