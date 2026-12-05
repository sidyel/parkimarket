package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import sn.parkimarket.auth.application.RegistrationOptions;

@Schema(name = "RegistrationOptions")
public record RegistrationOptionsResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<String> smsCountries,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int passwordMinLength,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int otpLength) {

    static RegistrationOptionsResponse of(RegistrationOptions options) {
        return new RegistrationOptionsResponse(
                options.smsCountries(), options.passwordMinLength(), options.otpLength());
    }
}
