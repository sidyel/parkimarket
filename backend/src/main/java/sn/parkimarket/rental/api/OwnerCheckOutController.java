package sn.parkimarket.rental.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.common.storage.ImageUrls;
import sn.parkimarket.rental.application.CheckOutService;
import sn.parkimarket.rental.application.InspectionService;
import sn.parkimarket.rental.domain.ReturnFeeSettlement;

/** F-PRO-33 : « Véhicule rendu » avec l'état des lieux de retour et les frais (RG-15 à RG-17). */
@RestController
@RequestMapping("/api/v1/owner/reservations/{id}")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerCheckOut")
public class OwnerCheckOutController {

    private final CheckOutService checkOut;
    private final ImageUrls images;

    @PostMapping(
            value = "/check-out",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "checkOutReservation",
            summary = "Véhicule rendu, avec l'état des lieux de retour et les frais éventuels")
    public CheckOutResponse checkOut(
            @PathVariable UUID id,
            @RequestParam(required = false) Integer mileage,
            @RequestParam(required = false) Integer fuelLevel,
            @RequestParam(required = false) String notes,
            @RequestParam(required = false) List<String> damages,
            @RequestParam(required = false) Long damagesAmount,
            @RequestParam(required = false) ReturnFeeSettlement settlement,
            @RequestParam(name = "photos", required = false) List<MultipartFile> photos)
            throws IOException {
        List<byte[]> content = new ArrayList<>();
        for (MultipartFile photo : photos == null ? List.<MultipartFile>of() : photos) {
            content.add(photo.getBytes());
        }
        var result = checkOut.checkOut(
                CurrentUser.id().orElseThrow(),
                id,
                new CheckOutService.Input(
                        mileage,
                        fuelLevel,
                        damagesAmount,
                        settlement,
                        new InspectionService.Input(mileage, fuelLevel, notes, damages, content, false)));
        return new CheckOutResponse(
                ReturnFeesResponse.of(result.fee()),
                InspectionResponse.of(
                        new InspectionService.View(result.inspection(), List.of(), List.of(), false), images));
    }

    @GetMapping(value = "/check-out/preview", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "previewReturnFees", summary = "Frais calculés avant de valider le retour")
    public ReturnFeesResponse.Preview preview(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "-1") int mileage,
            @RequestParam(defaultValue = "-1") int fuelLevel,
            @RequestParam(defaultValue = "0") long damagesAmount) {
        return ReturnFeesResponse.Preview.of(
                checkOut.preview(CurrentUser.id().orElseThrow(), id, mileage, fuelLevel, damagesAmount));
    }

    @GetMapping(value = "/return-fees", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listReservationReturnFees", summary = "Frais du retour (aucun ou un)")
    public List<ReturnFeesResponse> fees(@PathVariable UUID id) {
        return checkOut.forStaff(CurrentUser.id().orElseThrow(), id).stream()
                .map(ReturnFeesResponse::of)
                .toList();
    }

    /** Retour enregistré et frais. */
    @io.swagger.v3.oas.annotations.media.Schema(name = "CheckOutResult")
    public record CheckOutResponse(
            @io.swagger.v3.oas.annotations.media.Schema(
                    requiredMode = io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED)
            ReturnFeesResponse fees,

            @io.swagger.v3.oas.annotations.media.Schema(
                    requiredMode = io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED)
            InspectionResponse inspection) {}
}
