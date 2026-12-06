package sn.parkimarket.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record ResetPasswordRequest(
        @NotBlank @Size(max = 254) String identifier,
        @NotBlank @Pattern(regexp = "[0-9]{4,10}") String code,
        @NotBlank @Size(max = 200) String newPassword) {

    @Override
    public String toString() {
        return "ResetPasswordRequest[…]";
    }
}
