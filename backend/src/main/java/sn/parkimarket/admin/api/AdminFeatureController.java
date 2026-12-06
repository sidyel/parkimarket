package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.FeatureAdminService;
import sn.parkimarket.admin.application.FeatureService;
import sn.parkimarket.admin.application.ImplementedFeatures;

/** Activation des modules par l'administrateur (9.7, F-ADM-53). */
@RestController
@RequestMapping("/api/v1/admin/features")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminFeatures")
public class AdminFeatureController {

    private final FeatureService features;
    private final FeatureAdminService admin;
    private final ImplementedFeatures implemented;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getAdminFeatures", summary = "État des modules (9.7)")
    public AdminFeaturesResponse getFeatures() {
        features.refresh();
        return AdminFeaturesResponse.of(features.enabledFeatures(), implemented);
    }

    @PutMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "updateFeatures",
            summary = "Active ou désactive les modules ; un mode de paiement au moins reste actif")
    public AdminFeaturesResponse updateFeatures(
            @Valid @RequestBody FeaturesRequest request, @Parameter(hidden = true) HttpServletRequest http) {
        return AdminFeaturesResponse.of(admin.update(request.toMap(), http.getRemoteAddr()), implemented);
    }
}
