package sn.parkimarket.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.UUID;

public record VerifyOtpRequest(
        @NotNull UUID registrationId,
        @NotBlank @Pattern(regexp = "[0-9]{4,10}") String code) {

    @Override
    public String toString() {
        return "VerifyOtpRequest[registrationId=" + registrationId + "]";
    }
}
