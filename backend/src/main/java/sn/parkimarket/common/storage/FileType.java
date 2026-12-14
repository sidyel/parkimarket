package sn.parkimarket.common.storage;

import java.util.Arrays;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/** Formats conservés, reconnus sur le contenu (SEC-06). */
@Getter
@RequiredArgsConstructor
public enum FileType {
    JPEG("jpg", "image/jpeg"),
    PNG("png", "image/png"),
    PDF("pdf", "application/pdf");

    private final String extension;
    private final String contentType;

    public static FileType ofContentType(String contentType) {
        return Arrays.stream(values())
                .filter(type -> type.contentType.equals(contentType))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Format inconnu : " + contentType));
    }
}
