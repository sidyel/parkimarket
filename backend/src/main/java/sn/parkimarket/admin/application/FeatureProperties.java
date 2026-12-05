package sn.parkimarket.admin.application;

import jakarta.validation.constraints.NotNull;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.features")
public record FeatureProperties(@NotNull Duration cacheTtl) {}
