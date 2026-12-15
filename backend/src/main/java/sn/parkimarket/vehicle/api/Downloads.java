package sn.parkimarket.vehicle.api;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import sn.parkimarket.vehicle.application.VehicleService.DocumentFile;

final class Downloads {

    private Downloads() {}

    /** Un document privé n'est jamais mis en cache, ni réinterprété par le navigateur. */
    static ResponseEntity<byte[]> respond(DocumentFile file) {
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
}
