package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.parking.application.EstablishmentReviewService;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingStatus;

/**
 * F-ADM-02 « À traiter ». Chaque étape y ajoute son bloc (annonces en 2.7) ; il passera dans le module admin quand
 * il en réunira plusieurs.
 */
@RestController
@RequestMapping("/api/v1/admin/inbox")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminInbox")
public class AdminInboxController {

    private static final int SHOWN = 10;

    private final EstablishmentReviewService reviews;

    @Schema(name = "AdminInbox")
    public record Inbox(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long pendingParkingCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<AdminParkingSummary> pendingParkings,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long recheckCount,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<AdminParkingSummary> rechecks) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getInbox")
    public Inbox inbox() {
        Page<Parking> pending = reviews.search(null, ParkingStatus.EN_ATTENTE_VALIDATION, 0, SHOWN);
        Page<Parking> rechecks = reviews.toRecheck(SHOWN);
        return new Inbox(
                pending.getTotalElements(),
                pending.map(AdminParkingSummary::of).getContent(),
                rechecks.getTotalElements(),
                rechecks.map(AdminParkingSummary::of).getContent());
    }
}
