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
import sn.parkimarket.rental.application.InspectionService;

/** F-PRO-32 : « Véhicule remis » avec l'état des lieux de départ (photos en multipart). */
@RestController
@RequestMapping("/api/v1/owner/reservations/{id}")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerInspections")
public class OwnerInspectionController {

    private final InspectionService inspections;
    private final ImageUrls images;

    @PostMapping(
            value = "/check-in",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "checkInReservation",
            summary = "Véhicule remis, avec l'état des lieux de départ (6 photos au moins)")
    public InspectionResponse checkIn(
            @PathVariable UUID id,
            @RequestParam(required = false) Integer mileage,
            @RequestParam(required = false) Integer fuelLevel,
            @RequestParam(required = false) String notes,
            @RequestParam(required = false) List<String> damages,
            @RequestParam(required = false, defaultValue = "false") boolean depositReceived,
            @RequestParam(name = "photos", required = false) List<MultipartFile> photos)
            throws IOException {
        List<byte[]> content = new ArrayList<>();
        for (MultipartFile photo : photos == null ? List.<MultipartFile>of() : photos) {
            content.add(photo.getBytes());
        }
        return InspectionResponse.of(
                inspections.checkIn(
                        CurrentUser.id().orElseThrow(),
                        id,
                        new InspectionService.Input(mileage, fuelLevel, notes, damages, content, depositReceived)),
                images);
    }

    @GetMapping(value = "/inspections", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listReservationInspections")
    public List<InspectionResponse> list(@PathVariable UUID id) {
        return inspections.forStaff(CurrentUser.id().orElseThrow(), id).stream()
                .map(view -> InspectionResponse.of(view, images))
                .toList();
    }
}
