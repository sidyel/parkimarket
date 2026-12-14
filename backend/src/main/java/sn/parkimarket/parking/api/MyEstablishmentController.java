package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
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
import sn.parkimarket.parking.application.EstablishmentService;
import sn.parkimarket.parking.domain.DocumentType;

/** Les établissements du compte connecté (F-PRO-01, F-PRO-03) ; ouvert avant le rôle OWNER. */
@RestController
@RequestMapping("/api/v1/me/establishments")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MyEstablishments")
public class MyEstablishmentController {

    private final EstablishmentService establishments;
    private final ImageUrls images;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyEstablishments")
    public List<EstablishmentResponse> list() {
        return establishments.mine(user()).stream()
                .map(dossier -> EstablishmentResponse.of(dossier, images))
                .toList();
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMyEstablishment")
    public EstablishmentResponse get(@PathVariable UUID id) {
        return EstablishmentResponse.of(establishments.get(user(), id), images);
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "requestEstablishment", summary = "Demande d'ouverture (F-PRO-01)")
    public EstablishmentResponse create(@Valid @RequestBody EstablishmentRequest request) {
        return EstablishmentResponse.of(establishments.request(user(), request.toData()), images);
    }

    @PutMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "correctEstablishment", summary = "Correction d'un dossier refusé")
    public EstablishmentResponse correct(@PathVariable UUID id, @Valid @RequestBody EstablishmentRequest request) {
        return EstablishmentResponse.of(establishments.correct(user(), id, request.toData()), images);
    }

    @PostMapping(value = "/{id}/resubmit", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "resubmitEstablishment", summary = "Renvoi en validation (9.6)")
    public EstablishmentResponse resubmit(@PathVariable UUID id) {
        return EstablishmentResponse.of(establishments.resubmit(user(), id), images);
    }

    @DeleteMapping("/{id}/documents/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteEstablishmentDocument")
    public void removeDocument(
            @PathVariable UUID id, @PathVariable UUID documentId, @Parameter(hidden = true) HttpServletRequest http) {
        establishments.removeDocument(user(), id, documentId, http.getRemoteAddr());
    }

    @PostMapping(
            value = "/{id}/documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadEstablishmentDocument", summary = "PDF, JPEG ou PNG (SEC-06)")
    public EstablishmentResponse addDocument(
            @PathVariable UUID id,
            @RequestParam DocumentType type,
            @RequestPart("file") MultipartFile file,
            @Parameter(hidden = true) HttpServletRequest http)
            throws IOException {
        return EstablishmentResponse.of(
                establishments.addDocument(user(), id, type, file.getBytes(), http.getRemoteAddr()), images);
    }

    @GetMapping("/{id}/documents/{documentId}/content")
    @Operation(operationId = "downloadMyDocument")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> document(
            @PathVariable UUID id, @PathVariable UUID documentId, @Parameter(hidden = true) HttpServletRequest http) {
        return Documents.respond(establishments.ownDocument(user(), id, documentId, http.getRemoteAddr()));
    }

    @PostMapping(
            value = "/{id}/photos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadEstablishmentPhoto")
    public EstablishmentResponse addPhoto(@PathVariable UUID id, @RequestPart("file") MultipartFile file)
            throws IOException {
        return EstablishmentResponse.of(establishments.addPhoto(user(), id, file.getBytes()), images);
    }

    @DeleteMapping("/{id}/photos/{photoId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteEstablishmentPhoto")
    public void removePhoto(@PathVariable UUID id, @PathVariable UUID photoId) {
        establishments.removePhoto(user(), id, photoId);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
