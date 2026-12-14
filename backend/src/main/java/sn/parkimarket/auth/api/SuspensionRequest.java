package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(name = "SuspensionInput")
public record SuspensionRequest(@NotBlank @Size(max = 500) String reason) {}
