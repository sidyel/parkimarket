package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.web.PageResponse;
import sn.parkimarket.user.application.IdentityReviewService;

/** F-ADM-12 : pièces d'identité et permis à contrôler. */
@RestController
@RequestMapping("/api/v1/admin/identity")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminIdentity")
public class AdminIdentityController {

    private final IdentityReviewService reviews;

    public record RejectionRequest(
            @NotBlank @Size(max = 500) String reason) {}

    @GetMapping(value = "/pending", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listPendingIdentities", summary = "Clients ayant une pièce à contrôler")
    public PageResponse<IdentityResponse> pending(
            @RequestParam(defaultValue = "1") int page, @RequestParam(defaultValue = "20") int size) {
        return PageResponse.from(
                reviews.pending(Math.max(page, 1), Math.min(Math.max(size, 1), 100)), IdentityResponse::of);
    }

    @GetMapping(value = "/{userId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getClientIdentity")
    public IdentityResponse get(@PathVariable UUID userId) {
        return IdentityResponse.of(reviews.overview(userId));
    }

    @GetMapping("/{userId}/documents/{documentId}/content")
    @Operation(operationId = "downloadIdentityDocument")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> content(
            @PathVariable UUID userId,
            @PathVariable UUID documentId,
            @Parameter(hidden = true) HttpServletRequest http) {
        var file = reviews.file(userId, documentId, http.getRemoteAddr());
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

    @PostMapping(value = "/{userId}/documents/{documentId}/approve", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "approveIdentityDocument")
    public IdentityResponse approve(
            @PathVariable UUID userId,
            @PathVariable UUID documentId,
            @Parameter(hidden = true) HttpServletRequest http) {
        return IdentityResponse.of(reviews.approve(admin(), userId, documentId, http.getRemoteAddr()));
    }

    @PostMapping(value = "/{userId}/documents/{documentId}/reject", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "rejectIdentityDocument")
    public IdentityResponse reject(
            @PathVariable UUID userId,
            @PathVariable UUID documentId,
            @Valid @RequestBody RejectionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return IdentityResponse.of(reviews.reject(admin(), userId, documentId, request.reason(), http.getRemoteAddr()));
    }

    private static UUID admin() {
        return CurrentUser.id().orElseThrow();
    }
}
