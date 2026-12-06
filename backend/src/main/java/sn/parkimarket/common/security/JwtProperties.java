package sn.parkimarket.common.security;

import jakarta.validation.constraints.NotNull;
import java.nio.file.Path;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** @param generateIfMissing réservé au développement et aux tests */
@Validated
@ConfigurationProperties("app.jwt")
public record JwtProperties(
        @NotNull Path privateKeyPath, @NotNull Path publicKeyPath, boolean generateIfMissing) {}
