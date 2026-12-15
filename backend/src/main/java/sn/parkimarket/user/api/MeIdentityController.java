package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.user.application.IdentityService;
import sn.parkimarket.user.domain.IdentityDocumentType;

/** F-CLI-05, RG-14 : pièces et dates du conducteur. Le numéro d'une pièce ne revient jamais en entier. */
@RestController
@RequestMapping("/api/v1/me/identity")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeIdentity")
public class MeIdentityController {

    private final IdentityService identity;

    @Schema(name = "DriverRequest")
    public record DriverRequest(
            @Schema(description = "Date de naissance") LocalDate birthDate,

            @Schema(description = "Date d'obtention du permis")
            LocalDate licenseDate) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMyIdentity")
    public IdentityResponse get() {
        return IdentityResponse.of(identity.overview(user()));
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "saveMyDriver", summary = "Date de naissance et date du permis (RG-14)")
    public IdentityResponse saveDriver(@Valid @RequestBody DriverRequest request) {
        identity.saveDriver(user(), request.birthDate(), request.licenseDate());
        return IdentityResponse.of(identity.overview(user()));
    }

    @PostMapping(
            value = "/documents",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "uploadIdentityDocument")
    public IdentityResponse.Document addDocument(
            @RequestParam IdentityDocumentType type,
            @RequestParam(required = false) @Size(max = 40) String number,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate expiresOn,
            @RequestPart("file") MultipartFile file,
            @Parameter(hidden = true) HttpServletRequest http)
            throws IOException {
        return IdentityResponse.Document.of(
                identity.addDocument(user(), type, number, expiresOn, file.getBytes(), http.getRemoteAddr()));
    }

    @DeleteMapping("/documents/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteIdentityDocument")
    public void removeDocument(@PathVariable UUID documentId, @Parameter(hidden = true) HttpServletRequest http) {
        identity.removeDocument(user(), documentId, http.getRemoteAddr());
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
