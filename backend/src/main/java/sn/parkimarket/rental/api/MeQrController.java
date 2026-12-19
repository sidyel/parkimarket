package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.qr.QrCodes;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.rental.application.CounterReservationService;

/** F-CLI-43 : le QR code de ma location, à présenter à l'établissement. */
@RestController
@RequestMapping("/api/v1/me/reservations/{id}/qr")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeQr")
public class MeQrController {

    private static final int SIZE = 320;

    private final CounterReservationService counter;

    @GetMapping(produces = MediaType.IMAGE_PNG_VALUE)
    @Operation(operationId = "getMyReservationQr", summary = "QR code de ma réservation (image PNG)")
    public ResponseEntity<byte[]> get(@PathVariable UUID id) {
        String content = counter.qrContent(CurrentUser.id().orElseThrow(), id);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_PNG)
                .body(QrCodes.png(content, SIZE));
    }
}
