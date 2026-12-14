package sn.parkimarket.auth.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import sn.parkimarket.auth.application.UserAdminService;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.user.domain.User;

@Schema(name = "AdminUserDetail")
public record AdminUserDetail(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) AdminUserSummary account,
        ImageSet avatar,
        String address,
        String city,
        LocalDate birthDate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean phoneVerified,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean emailVerified,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean identityVerified,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) int noShowCount,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) List<HistoryEntry> history) {

    @Schema(name = "UserHistoryEntry")
    public record HistoryEntry(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String action,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant at,

            String actorName,
            String reason) {}

    static AdminUserDetail of(UserAdminService.Detail detail, ImageSet avatar) {
        User user = detail.user();
        return new AdminUserDetail(
                AdminUserSummary.of(user),
                avatar,
                user.getAddress(),
                user.getCity(),
                user.getBirthDate(),
                user.isPhoneVerified(),
                user.isEmailVerified(),
                user.isIdentityVerified(),
                user.getNoShowCount(),
                detail.history().stream().map(AdminUserDetail::entry).toList());
    }

    private static HistoryEntry entry(UserAdminService.Entry entry) {
        var values = entry.audit().after();
        String reason = values == null ? null : (String) values.get("reason");
        return new HistoryEntry(entry.audit().action(), entry.audit().at(), entry.actorName(), reason);
    }
}
