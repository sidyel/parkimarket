package sn.parkimarket.finance.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.UUID;
import sn.parkimarket.finance.domain.Settlement;

@Schema(name = "Settlement")
public record SettlementResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID ownerId,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String direction,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long amount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String method,
        String reference,
        String note,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long platformOwed,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) long ownerOwed,

        @Schema(description = "Règlement que celui-ci corrige")
        UUID reversesSettlementId,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Corrigé par un règlement inverse")
        boolean reversed,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) Instant createdAt) {

    static SettlementResponse of(Settlement settlement, boolean reversed) {
        return new SettlementResponse(
                settlement.getId(),
                settlement.getOwnerId(),
                settlement.getDirection().name(),
                settlement.getAmount(),
                settlement.getMethod().name(),
                settlement.getReference(),
                settlement.getNote(),
                settlement.getPlatformOwed(),
                settlement.getOwnerOwed(),
                settlement.getReversesSettlementId(),
                reversed,
                settlement.getCreatedAt());
    }
}
