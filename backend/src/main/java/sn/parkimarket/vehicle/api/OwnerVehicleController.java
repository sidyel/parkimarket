package sn.parkimarket.vehicle.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.vehicle.application.VehicleService;
import sn.parkimarket.vehicle.application.VehicleViews.View;
import sn.parkimarket.vehicle.domain.VehicleDocumentType;
import sn.parkimarket.vehicle.domain.VehicleStatus;

/** F-PRO-10, 11, 12, 14 : les véhicules du propriétaire. */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerVehicles")
public class OwnerVehicleController {

    private final VehicleService vehicles;
    private final ImageUrls images;

    public record StatusRequest(@NotNull VehicleStatus status) {}

    public record PhotoOrderRequest(@NotNull List<UUID> photoIds) {}

    @GetMapping(value = "/parkings/{pid}/vehicles", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listVehicles")
    public List<VehicleResponse> list(@PathVariable UUID pid) {
        return vehicles.list(user(), pid).stream().map(this::view).toList();
    }

    @PostMapping(value = "/parkings/{pid}/vehicles", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createVehicle")
    public VehicleResponse create(@PathVariable UUID pid, @Valid @RequestBody VehicleInput input) {
        return view(vehicles.create(user(), pid, input.toDetails()));
    }

    @GetMapping(value = "/vehicles/{vid}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getVehicle")
    public VehicleResponse get(@PathVariable UUID vid) {
        return view(vehicles.get(user(), vid));
    }

    @PutMapping(value = "/vehicles/{vid}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateVehicle")
    public VehicleResponse update(@PathVariable UUID vid, @Valid @RequestBody VehicleInput input) {
        return view(vehicles.update(user(), vid, input.toDetails()));
    }

    @PutMapping(value = "/vehicles/{vid}/status", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "changeVehicleStatus")
    public VehicleResponse status(@PathVariable UUID vid, @Valid @RequestBody StatusRequest request) {
        return view(vehicles.changeStatus(user(), vid, request.status()));
    }

    @DeleteMapping("/vehicles/{vid}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteVehicle")
    public void delete(@PathVariable UUID vid) {
        vehicles.delete(user(), vid);
    }

    @PostMapping(
            value = "/vehicles/{vid}/photos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadVehiclePhoto")
    public VehicleResponse addPhoto(@PathVariable UUID vid, @RequestPart("file") MultipartFile file)
            throws IOException {
        return view(vehicles.addPhoto(user(), vid, file.getBytes()));
    }

    @PutMapping(value = "/vehicles/{vid}/photos/order", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "orderVehiclePhotos", summary = "La première est la photo principale")
    public VehicleResponse order(@PathVariable UUID vid, @Valid @RequestBody PhotoOrderRequest request) {
        return view(vehicles.reorderPhotos(user(), vid, request.photoIds()));
    }

    @DeleteMapping("/vehicles/{vid}/photos/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteVehiclePhoto")
    public void removePhoto(@PathVariable UUID vid, @PathVariable UUID photoId) {
        vehicles.removePhoto(user(), vid, photoId);
    }

    @PostMapping(
            value = "/vehicles/{vid}/documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadVehicleDocument")
    public VehicleResponse addDocument(
            @PathVariable UUID vid,
            @RequestParam VehicleDocumentType type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiresAt,
            @RequestPart("file") MultipartFile file)
            throws IOException {
        return view(vehicles.addDocument(user(), vid, type, expiresAt, file.getBytes()));
    }

    @DeleteMapping("/vehicles/{vid}/documents/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteVehicleDocument")
    public void removeDocument(@PathVariable UUID vid, @PathVariable UUID documentId) {
        vehicles.removeDocument(user(), vid, documentId);
    }

    @GetMapping("/vehicles/{vid}/documents/{documentId}/content")
    @Operation(operationId = "downloadMyVehicleDocument")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> document(
            @PathVariable UUID vid, @PathVariable UUID documentId, @Parameter(hidden = true) HttpServletRequest http) {
        return Downloads.respond(vehicles.ownDocument(user(), vid, documentId, http.getRemoteAddr()));
    }

    private VehicleResponse view(View view) {
        return VehicleResponse.of(view, images);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
