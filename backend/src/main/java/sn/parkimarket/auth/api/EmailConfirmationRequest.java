package sn.parkimarket.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record EmailConfirmationRequest(
        @NotBlank @Pattern(regexp = "[0-9]{4,10}") String code) {

    @Override
    public String toString() {
        return "EmailConfirmationRequest[…]";
    }
}
