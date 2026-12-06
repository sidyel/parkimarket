package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import sn.parkimarket.user.application.ProfileOptions;

@Schema(name = "ProfileOptions")
public record ProfileOptionsResponse(
        @ArraySchema(arraySchema = @Schema(requiredMode = Schema.RequiredMode.REQUIRED))
        List<String> locales,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int photoMaxBytes) {

    static ProfileOptionsResponse of(ProfileOptions options) {
        return new ProfileOptionsResponse(options.locales(), options.photoMaxBytes());
    }
}
