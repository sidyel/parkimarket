package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.rental.application.CheckOutService;
import sn.parkimarket.rental.application.InspectionService;
import sn.parkimarket.rental.application.RentalDisputeService;

/** F-ADM-40 : le dossier d'un litige de location, les deux versions et les états des lieux. */
@RestController
@RequestMapping("/api/v1/admin/reservations/{id}/dispute-file")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminRentalDisputes")
public class AdminRentalDisputeController {

    private final RentalDisputeService disputes;
    private final InspectionService inspections;
    private final CheckOutService checkOut;
    private final ImageUrls images;

    @Schema(name = "RentalDisputeFile")
    public record DisputeFile(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<DisputeResponse> disputes,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<InspectionResponse> inspections,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<ReturnFeesResponse> returnFees) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getRentalDisputeFile", summary = "Dossier du litige : versions, états des lieux, frais")
    public DisputeFile get(@PathVariable UUID id) {
        return new DisputeFile(
                disputes.forAdmin(id).stream()
                        .map(view -> DisputeResponse.of(view, images))
                        .toList(),
                inspections.forAdmin(id).stream()
                        .map(view -> InspectionResponse.of(view, images))
                        .toList(),
                checkOut.forAdmin(id).map(ReturnFeesResponse::of).stream().toList());
    }
}
