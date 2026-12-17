package sn.parkimarket.messaging.api;

import java.io.IOException;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.messaging.application.MessagingService;

final class Attachments {

    private Attachments() {}

    /** Une pièce privée n'est jamais mise en cache, ni réinterprétée par le navigateur. */
    static ResponseEntity<byte[]> respond(MessagingService.AttachmentFile file) {
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff")
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(file.name())
                                .build()
                                .toString())
                .contentType(MediaType.parseMediaType(file.contentType()))
                .body(file.content());
    }

    static MessagingService.Upload upload(MultipartFile file) throws IOException {
        return file == null || file.isEmpty() ? null : new MessagingService.Upload(file.getBytes());
    }
}
