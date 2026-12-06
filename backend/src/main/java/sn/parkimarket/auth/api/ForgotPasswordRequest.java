package sn.parkimarket.auth.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** @param identifier numéro au format international ou adresse e-mail */
public record ForgotPasswordRequest(
        @NotBlank @Size(max = 254) String identifier) {}
