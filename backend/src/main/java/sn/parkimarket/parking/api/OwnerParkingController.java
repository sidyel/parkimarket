package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.parking.application.OwnerProfileService;
import sn.parkimarket.parking.application.OwnerProfileService.Picture;

/** F-PRO-02, F-PRO-03 : espace propriétaire. */
@RestController
@RequestMapping("/api/v1/owner/parkings")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
@Tag(name = "OwnerParkings")
public class OwnerParkingController {

    private final OwnerProfileService profiles;
    private final ImageUrls images;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listOwnerParkings")
    public List<EstablishmentResponse> list() {
        return profiles.mine(user()).stream()
                .map(dossier -> EstablishmentResponse.of(dossier, images))
                .toList();
    }

    @GetMapping(value = "/{pid}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getOwnerParking")
    public EstablishmentResponse get(@PathVariable UUID pid) {
        return EstablishmentResponse.of(profiles.get(user(), pid), images);
    }

    @PutMapping(value = "/{pid}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateOwnerParking")
    public EstablishmentResponse update(
            @PathVariable UUID pid,
            @Valid @RequestBody ProfileRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return EstablishmentResponse.of(
                profiles.update(user(), pid, request.toProfile(), http.getRemoteAddr()), images);
    }

    @PostMapping(
            value = "/{pid}/logo",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadParkingLogo")
    public EstablishmentResponse logo(@PathVariable UUID pid, @RequestPart("file") MultipartFile file)
            throws IOException {
        return EstablishmentResponse.of(profiles.changePicture(user(), pid, Picture.LOGO, file.getBytes()), images);
    }

    @PostMapping(
            value = "/{pid}/banner",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadParkingBanner")
    public EstablishmentResponse banner(@PathVariable UUID pid, @RequestPart("file") MultipartFile file)
            throws IOException {
        return EstablishmentResponse.of(profiles.changePicture(user(), pid, Picture.BANNER, file.getBytes()), images);
    }

    @DeleteMapping("/{pid}/logo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteParkingLogo")
    public void removeLogo(@PathVariable UUID pid) {
        profiles.removePicture(user(), pid, Picture.LOGO);
    }

    @DeleteMapping("/{pid}/banner")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteParkingBanner")
    public void removeBanner(@PathVariable UUID pid) {
        profiles.removePicture(user(), pid, Picture.BANNER);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
