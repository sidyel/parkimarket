package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.parking.application.PublicParkingService;

/** F-CLI-15. */
@RestController
@RequestMapping("/api/v1/public/parkings")
@RequiredArgsConstructor
@Tag(name = "PublicParkings")
public class PublicParkingController {

    private final PublicParkingService parkings;
    private final ImageUrls images;

    @GetMapping(value = "/{slug}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getPublicParking")
    public PublicParkingResponse get(@PathVariable String slug) {
        return PublicParkingResponse.of(parkings.bySlug(slug), images);
    }
}
