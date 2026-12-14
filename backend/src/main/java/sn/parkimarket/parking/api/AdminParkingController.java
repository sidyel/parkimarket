package sn.parkimarket.parking.api;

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
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.common.web.PageResponse;
import sn.parkimarket.parking.application.EstablishmentReviewService;
import sn.parkimarket.parking.application.EstablishmentReviewService.Act;
import sn.parkimarket.parking.application.EstablishmentService;
import sn.parkimarket.parking.application.EstablishmentService.Dossier;
import sn.parkimarket.parking.domain.ParkingStatus;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** F-ADM-11, F-ADM-13 : validation et suspension des établissements. */
@RestController
@RequestMapping("/api/v1/admin/parkings")
@PreAuthorize("hasRole('ADMIN')")
@Validated
@RequiredArgsConstructor
@Tag(name = "AdminParkings")
public class AdminParkingController {

    private final EstablishmentReviewService reviews;
    private final EstablishmentService establishments;
    private final UserService users;
    private final ImageUrls images;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "searchParkings")
    public PageResponse<AdminParkingSummary> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) ParkingStatus status,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return PageResponse.from(reviews.search(q, status, page, size), AdminParkingSummary::of);
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getParking")
    public AdminParking get(@PathVariable UUID id) {
        return view(reviews.get(id));
    }

    @PostMapping(value = "/{id}/approve", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "approveParking")
    public AdminParking approve(
            @PathVariable UUID id,
            @Valid @RequestBody DecisionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.approve(act(id, request.version(), http)));
    }

    @PostMapping(value = "/{id}/reject", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "rejectParking")
    public AdminParking reject(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonedDecisionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.reject(act(id, request.version(), http), request.reason()));
    }

    @PostMapping(value = "/{id}/suspend", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "suspendParking")
    public AdminParking suspend(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonedDecisionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.suspend(act(id, request.version(), http), request.reason()));
    }

    @PostMapping(value = "/{id}/reactivate", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "reactivateParking")
    public AdminParking reactivate(
            @PathVariable UUID id,
            @Valid @RequestBody DecisionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.reactivate(act(id, request.version(), http)));
    }

    @PostMapping(value = "/{id}/verify", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "verifyParking", summary = "Attribue le badge « vérifié »")
    public AdminParking verify(
            @PathVariable UUID id,
            @Valid @RequestBody DecisionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.verify(act(id, request.version(), http)));
    }

    @PostMapping(value = "/{id}/unverify", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "unverifyParking", summary = "Retire le badge, motif obligatoire")
    public AdminParking unverify(
            @PathVariable UUID id,
            @Valid @RequestBody ReasonedDecisionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.unverify(act(id, request.version(), http), request.reason()));
    }

    @PostMapping(value = "/{id}/dismiss-check", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "dismissParkingCheck", summary = "Contrôle refait, sans badge")
    public AdminParking dismissCheck(
            @PathVariable UUID id,
            @Valid @RequestBody DecisionRequest request,
            @Parameter(hidden = true) HttpServletRequest http) {
        return view(reviews.dismissRecheck(act(id, request.version(), http)));
    }

    @GetMapping("/{id}/documents/{documentId}/content")
    @Operation(operationId = "downloadDocument")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> document(
            @PathVariable UUID id, @PathVariable UUID documentId, @Parameter(hidden = true) HttpServletRequest http) {
        return Documents.respond(establishments.documentForAdmin(id, documentId, http.getRemoteAddr()));
    }

    private static Act act(UUID id, long version, HttpServletRequest http) {
        return new Act(id, version, CurrentUser.id().orElseThrow(), http.getRemoteAddr());
    }

    private AdminParking view(Dossier dossier) {
        User owner = users.findById(dossier.parking().getOwnerId()).orElseThrow();
        return AdminParking.of(dossier, owner, images);
    }
}
