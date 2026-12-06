package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import sn.parkimarket.auth.application.Session;
import sn.parkimarket.user.api.MeResponse;

/** Le jeton de renouvellement n'y figure jamais : il voyage dans un cookie (11.1). */
@Schema(name = "Session")
public record SessionResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String accessToken,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant expiresAt,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) MeResponse user) {

    static SessionResponse of(Session session) {
        return new SessionResponse(session.accessToken(), session.accessExpiresAt(), MeResponse.of(session.user()));
    }

    @Override
    public String toString() {
        return "SessionResponse[…]";
    }
}
