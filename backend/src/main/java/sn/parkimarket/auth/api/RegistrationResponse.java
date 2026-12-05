package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.auth.application.RegistrationReceipt;
import sn.parkimarket.auth.domain.OtpChannel;

@Schema(name = "Registration", description = "Inscription en attente de validation (F-CLI-01)")
public record RegistrationResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID registrationId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) OtpChannel channel,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String destination,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant expiresAt) {

    static RegistrationResponse of(RegistrationReceipt receipt) {
        return new RegistrationResponse(
                receipt.registrationId(), receipt.channel(), receipt.destination(), receipt.expiresAt());
    }
}
