package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.admin.application.FeatureService;

@RestController
@RequestMapping("/api/v1/public/features")
@RequiredArgsConstructor
@Tag(name = "Features")
public class PublicFeatureController {

    private final FeatureService features;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getFeatures", summary = "Modules activés (9.7)")
    public FeaturesResponse getFeatures() {
        return FeaturesResponse.of(features.enabledFeatures());
    }
}
