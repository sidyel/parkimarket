package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.Hidden;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.user.application.ProfileService;

@RestController
@RequestMapping("/api/v1/public")
@RequiredArgsConstructor
@Tag(name = "Profile")
public class ProfilePublicController {

    private final ProfileService profiles;

    @GetMapping(path = "/profile-options", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getProfileOptions")
    public ProfileOptionsResponse getProfileOptions() {
        return ProfileOptionsResponse.of(profiles.options());
    }

    /** Photos de profil : publiques, sous un nom impossible à deviner, jamais réécrites. */
    @Hidden
    @GetMapping("/avatars/{name}")
    public ResponseEntity<byte[]> avatar(@PathVariable String name) {
        return profiles.avatar(name)
                .map(content -> ResponseEntity.ok()
                        .cacheControl(CacheControl.maxAge(Duration.ofDays(365))
                                .cachePublic()
                                .immutable())
                        .contentType(name.endsWith(".png") ? MediaType.IMAGE_PNG : MediaType.IMAGE_JPEG)
                        .body(content))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}
