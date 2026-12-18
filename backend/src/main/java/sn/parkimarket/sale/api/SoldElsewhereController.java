package sn.parkimarket.sale.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.sale.application.OffPlatformSaleService;

/** F-PRO-43 : vente hors plateforme. */
@RestController
@RequestMapping("/api/v1/owner")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerSoldElsewhere")
public class SoldElsewhereController {

    private final OffPlatformSaleService service;

    @Schema(name = "SoldElsewhereRequest")
    public record Input(@Size(max = 300) String note) {}

    @Schema(name = "SoldElsewhereResult")
    public record Result(
            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description =
                            "Vrai si l'administrateur a été prévenu (essai ou offre d'un client de la plateforme)")
            boolean reviewed) {}

    @PostMapping(
            value = "/vehicles/{vid}/sold-elsewhere",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "declareSoldElsewhere",
            summary = "Déclarer le véhicule vendu hors plateforme : annonces fermées, sans commission (F-PRO-43)")
    public Result declare(
            @PathVariable UUID vid,
            @Valid @RequestBody Input input,
            @Parameter(hidden = true) HttpServletRequest http) {
        return new Result(service.declare(CurrentUser.id().orElseThrow(), vid, input.note(), http.getRemoteAddr()));
    }
}
