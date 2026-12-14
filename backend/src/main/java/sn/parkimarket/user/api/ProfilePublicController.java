package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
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
}
