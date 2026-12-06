package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;

@Schema(name = "EmailChange")
public record EmailChangeResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant expiresAt) {}
