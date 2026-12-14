package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.user.application.ProfileService;

/** Chacun ne lit et ne modifie que son compte : l'identifiant vient du jeton (SEC-03). */
@RestController
@RequestMapping("/api/v1/me")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "Me")
public class MeController {

    private final ProfileService profiles;
    private final MeViews views;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMe")
    public MeResponse getMe() {
        return views.of(profiles.get(userId()));
    }

    @PutMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "updateMe", summary = "Modifie le profil (F-CLI-04)")
    public MeResponse updateMe(@Valid @RequestBody UpdateProfileRequest request) {
        return views.of(profiles.update(userId(), request.toUpdate()));
    }

    @PostMapping(
            path = "/photo",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "uploadPhoto", summary = "Photo de profil JPEG ou PNG (F-CLI-04, SEC-06)")
    public MeResponse uploadPhoto(@RequestPart("file") MultipartFile file) throws IOException {
        return views.of(profiles.changePhoto(userId(), file.getBytes()));
    }

    @DeleteMapping(path = "/photo", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "deletePhoto")
    public MeResponse deletePhoto() {
        return views.of(profiles.removePhoto(userId()));
    }

    private static UUID userId() {
        return CurrentUser.id().orElseThrow();
    }
}
