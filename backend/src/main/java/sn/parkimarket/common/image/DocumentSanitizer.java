package sn.parkimarket.common.image;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.storage.FileType;

/** SEC-06 : le type d'un document vient de son contenu ; les images sont réencodées sans métadonnées. */
@Component
@RequiredArgsConstructor
public class DocumentSanitizer {

    public static final String UNSUPPORTED_DOCUMENT = "UNSUPPORTED_DOCUMENT";
    private static final byte[] PDF_SIGNATURE = "%PDF-".getBytes(StandardCharsets.US_ASCII);

    private final ImageSanitizer images;

    public record Checked(FileType type, byte[] content) {}

    public Checked check(byte[] content, ImageSanitizer.Limits limits) {
        if (content.length > limits.maxBytes()) {
            throw new ApiException(
                    HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE, "Ce document est trop lourd.");
        }
        if (content.length > PDF_SIGNATURE.length
                && Arrays.equals(content, 0, PDF_SIGNATURE.length, PDF_SIGNATURE, 0, PDF_SIGNATURE.length)) {
            return new Checked(FileType.PDF, content);
        }
        try {
            ImageSanitizer.Photo photo = images.process(content, limits);
            return new Checked(FileType.valueOf(photo.type().name()), photo.content());
        } catch (ApiException ex) {
            if (ErrorCode.UNSUPPORTED_PHOTO.equals(ex.getCode())) {
                throw new ApiException(
                        HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                        UNSUPPORTED_DOCUMENT,
                        "Choisissez un document au format PDF, JPEG ou PNG.");
            }
            throw ex;
        }
    }
}
