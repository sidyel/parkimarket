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
import sn.parkimarket.rental.application.RentalDisputeService;

/** F-CLI-54 : le client ouvre un litige sur sa location ou répond à celui de l'établissement. */
@RestController
@RequestMapping("/api/v1/me/reservations/{id}")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeDisputes")
public class MeDisputeController {

    private final RentalDisputeService disputes;
    private final ImageUrls images;

    @GetMapping(value = "/disputes", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyReservationDisputes")
    public List<DisputeResponse> list(@PathVariable UUID id) {
        return disputes.forClient(CurrentUser.id().orElseThrow(), id).stream()
                .map(view -> DisputeResponse.of(view, images))
                .toList();
    }

    @PostMapping(
            value = "/disputes",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "openMyReservationDispute",
            summary = "Ouvre un litige : motif et description obligatoires")
    public DisputeResponse open(
            @PathVariable UUID id,
            @RequestParam(required = false) String reason,
            @RequestParam(required = false) String description,
            @RequestParam(name = "photos", required = false) List<MultipartFile> photos)
            throws IOException {
        return DisputeResponse.of(
                disputes.openAsClient(CurrentUser.id().orElseThrow(), id, statement(reason, description, photos)),
                images);
    }

    @PostMapping(
            value = "/disputes/response",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "respondMyReservationDispute", summary = "Donne sa version du litige")
    public DisputeResponse respond(
            @PathVariable UUID id,
            @RequestParam(required = false) String description,
            @RequestParam(name = "photos", required = false) List<MultipartFile> photos)
            throws IOException {
        return DisputeResponse.of(
                disputes.respondAsClient(CurrentUser.id().orElseThrow(), id, statement(null, description, photos)),
                images);
    }

    private static RentalDisputeService.Statement statement(
            String reason, String description, List<MultipartFile> photos) throws IOException {
        List<byte[]> content = new ArrayList<>();
        for (MultipartFile photo : photos == null ? List.<MultipartFile>of() : photos) {
            content.add(photo.getBytes());
        }
        return new RentalDisputeService.Statement(reason, description, content);
    }
}
