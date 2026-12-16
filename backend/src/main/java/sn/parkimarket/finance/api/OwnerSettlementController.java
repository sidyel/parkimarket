package sn.parkimarket.finance.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.finance.application.SettlementService;

/** F-PRO-63 : historique des règlements faits avec la plateforme. */
@RestController
@RequestMapping("/api/v1/owner/settlements")
@PreAuthorize("hasRole('OWNER')")
@RequiredArgsConstructor
@Tag(name = "OwnerSettlements")
public class OwnerSettlementController {

    private final SettlementService settlements;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMySettlements")
    public List<SettlementResponse> list() {
        return settlements.of(CurrentUser.id().orElseThrow()).stream()
                .map(settlement -> SettlementResponse.of(settlement, settlements.isReversed(settlement.getId())))
                .toList();
    }
}
