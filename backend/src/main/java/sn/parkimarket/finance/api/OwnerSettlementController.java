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
    private final sn.parkimarket.finance.application.SettlementSheetService sheets;

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @io.swagger.v3.oas.annotations.Operation(operationId = "getMySettlementSheet")
    public SettlementSheetResponse sheet(@org.springframework.web.bind.annotation.PathVariable java.util.UUID id) {
        return SettlementSheetResponse.of(sheets.sheet(CurrentUser.id().orElseThrow(), id));
    }

    @GetMapping(value = "/{id}/documents/{documentId}")
    @io.swagger.v3.oas.annotations.Operation(operationId = "downloadMySettlementDocument")
    @io.swagger.v3.oas.annotations.responses.ApiResponse(
            responseCode = "200",
            content =
                    @io.swagger.v3.oas.annotations.media.Content(
                            mediaType = "application/octet-stream",
                            schema = @io.swagger.v3.oas.annotations.media.Schema(type = "string", format = "binary")))
    public org.springframework.http.ResponseEntity<byte[]> document(
            @org.springframework.web.bind.annotation.PathVariable java.util.UUID id,
            @org.springframework.web.bind.annotation.PathVariable java.util.UUID documentId) {
        return SettlementSheetResponse.file(sheets.document(CurrentUser.id().orElseThrow(), id, documentId));
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMySettlements")
    public List<SettlementResponse> list() {
        return settlements.of(CurrentUser.id().orElseThrow()).stream()
                .map(settlement -> SettlementResponse.of(settlement, settlements.isReversed(settlement.getId())))
                .toList();
    }
}
