package sn.parkimarket.finance.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.finance.application.BalanceService;
import sn.parkimarket.user.application.UserService;

/** F-ADM-32 : soldes par propriétaire. */
@RestController
@RequestMapping("/api/v1/admin/balances")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminBalances")
public class AdminBalanceController {

    private final BalanceService balances;
    private final UserService users;

    @Schema(name = "AdminOwnerBalance")
    public record Row(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID ownerId,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String ownerName,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long platformOwes,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long ownerOwes,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long blocked,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long net,

            Instant oldestDebt) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listOwnerBalances")
    public List<Row> list() {
        List<UUID> owners = balances.ownersWithOpenItems();
        Map<UUID, String> names = users.displayNames(owners);
        return owners.stream()
                .map(owner -> {
                    var balance = balances.of(owner);
                    return new Row(
                            owner,
                            names.getOrDefault(owner, ""),
                            balance.platformOwes(),
                            balance.ownerOwes(),
                            balance.blocked(),
                            balance.net(),
                            balance.oldestDebt());
                })
                .toList();
    }
}
