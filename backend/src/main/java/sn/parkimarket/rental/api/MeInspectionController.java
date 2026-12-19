package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.rental.application.InspectionService;
import sn.parkimarket.rental.domain.InspectionType;

/** F-CLI-28 : le client consulte l'état des lieux et le signe (case à cocher et code reçu par SMS). */
@RestController
@RequestMapping("/api/v1/me/reservations/{id}")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeInspections")
public class MeInspectionController {

    private final InspectionService inspections;
    private final ImageUrls images;
    private final sn.parkimarket.rental.application.CheckOutService checkOut;

    @Schema(name = "SignatureCodeRequest")
    public record CodeRequest(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            InspectionType type) {}

    @Schema(name = "SignInspectionRequest")
    public record SignRequest(
            @NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            InspectionType type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "La case est cochée")
            boolean accepted,

            @NotBlank @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Code reçu par SMS")
            String code,

            @Size(max = 1000) @Schema(description = "Désaccord éventuel, vu de l'établissement et de l'admin")
            String comment) {}

    @GetMapping(value = "/inspections", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyReservationInspections")
    public List<InspectionResponse> list(@PathVariable UUID id) {
        return inspections.forClient(CurrentUser.id().orElseThrow(), id).stream()
                .map(view -> InspectionResponse.of(view, images))
                .toList();
    }

    @GetMapping(value = "/return-fees", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyReservationReturnFees", summary = "Frais du retour de ma réservation (aucun ou un)")
    public List<ReturnFeesResponse> fees(@PathVariable UUID id) {
        return checkOut.forClient(CurrentUser.id().orElseThrow(), id).stream()
                .map(ReturnFeesResponse::of)
                .toList();
    }

    @PostMapping(
            value = "/inspections/{type}/client-photos",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "addInspectionClientPhotos", summary = "Ajouter ses propres photos avant de signer")
    public List<InspectionResponse> photos(
            @PathVariable UUID id,
            @PathVariable InspectionType type,
            @RequestParam(name = "photos", required = false) List<MultipartFile> photos)
            throws IOException {
        UUID user = CurrentUser.id().orElseThrow();
        List<byte[]> content = new ArrayList<>();
        for (MultipartFile photo : photos == null ? List.<MultipartFile>of() : photos) {
            content.add(photo.getBytes());
        }
        inspections.addClientPhotos(user, id, type, content);
        return inspections.forClient(user, id).stream()
                .map(view -> InspectionResponse.of(view, images))
                .toList();
    }

    @PostMapping(value = "/sign-inspection/code", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "requestInspectionSignatureCode", summary = "Envoie par SMS le code de signature")
    public void code(@PathVariable UUID id, @Valid @RequestBody CodeRequest request, HttpServletRequest http) {
        inspections.requestSignatureCode(CurrentUser.id().orElseThrow(), id, request.type(), http.getRemoteAddr());
    }

    @PostMapping(
            value = "/sign-inspection",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "signInspection", summary = "Signer l'état des lieux (case à cocher et code)")
    public List<InspectionResponse> sign(@PathVariable UUID id, @Valid @RequestBody SignRequest request) {
        UUID user = CurrentUser.id().orElseThrow();
        inspections.sign(user, id, request.type(), request.accepted(), request.code(), request.comment());
        return inspections.forClient(user, id).stream()
                .map(view -> InspectionResponse.of(view, images))
                .toList();
    }
}
