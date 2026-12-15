package sn.parkimarket.vehicle.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.vehicle.application.VehicleReviewService;
import sn.parkimarket.vehicle.application.VehicleViews.View;

/** F-ADM-02 : documents à vérifier et modèles absents du référentiel. */
@RestController
@RequestMapping("/api/v1/admin/vehicles")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminVehicles")
public class AdminVehicleController {

    private static final int SHOWN = 10;

    private final VehicleReviewService reviews;
    private final ImageUrls images;

    public record RejectionRequest(
            @NotBlank @Size(max = 500) String reason) {}

    public record AttachModelRequest(@NotNull UUID modelId) {}

    public record NewModelRequest(
            @NotBlank @Size(max = 80) String brandName,
            @NotBlank @Size(max = 80) String modelName,
            @NotNull UUID categoryId,
            @Min(1) @Max(100) Short seats) {}

    @Schema(name = "VehicleInbox")
    public record Inbox(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long pendingDocumentCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<VehicleResponse> pendingDocuments,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long missingModelCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<VehicleResponse> missingModels) {}

    @GetMapping(value = "/inbox", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getVehicleInbox")
    public Inbox inbox() {
        Page<View> documents = reviews.pendingDocuments(SHOWN);
        Page<View> models = reviews.missingModels(SHOWN);
        return new Inbox(
                documents.getTotalElements(),
                documents.map(this::view).getContent(),
                models.getTotalElements(),
                models.map(this::view).getContent());
    }

    @GetMapping(value = "/{vid}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getAdminVehicle")
    public VehicleResponse get(@PathVariable UUID vid) {
        return view(reviews.get(vid));
    }

    @PostMapping(value = "/{vid}/documents/{documentId}/approve", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "approveVehicleDocument")
    public VehicleResponse approve(
            @PathVariable UUID vid, @PathVariable UUID documentId, @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.approveDocument(vid, documentId, http.getRemoteAddr()));
    }

    @PostMapping(value = "/{vid}/documents/{documentId}/reject", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "rejectVehicleDocument")
    public VehicleResponse reject(
            @PathVariable UUID vid,
            @PathVariable UUID documentId,
            @Valid @RequestBody RejectionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.rejectDocument(vid, documentId, request.reason(), http.getRemoteAddr()));
    }

    @PostMapping(value = "/{vid}/model", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "attachVehicleModel", summary = "Rattache à un modèle existant")
    public VehicleResponse attach(
            @PathVariable UUID vid,
            @Valid @RequestBody AttachModelRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.attachModel(vid, request.modelId(), http.getRemoteAddr()));
    }

    @PostMapping(value = "/{vid}/new-model", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "createVehicleModel", summary = "Ajoute le modèle au référentiel")
    public VehicleResponse create(
            @PathVariable UUID vid,
            @Valid @RequestBody NewModelRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.createModel(
                vid,
                request.brandName(),
                request.modelName(),
                request.categoryId(),
                request.seats(),
                http.getRemoteAddr()));
    }

    @GetMapping("/{vid}/documents/{documentId}/content")
    @Operation(operationId = "downloadVehicleDocument")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> document(
            @PathVariable UUID vid, @PathVariable UUID documentId, @Parameter(hidden = true) HttpServletRequest http) {
        return Downloads.respond(reviews.document(vid, documentId, http.getRemoteAddr()));
    }

    private VehicleResponse view(View view) {
        return VehicleResponse.of(view, images);
    }
}
