package sn.parkimarket.common.storage;

import io.swagger.v3.oas.annotations.media.Schema;

/** Une image en trois largeurs (UX-21), prête pour les attributs {@code src} et {@code srcset}. */
@Schema(name = "ImageSet")
public record ImageSet(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String src,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String srcset) {}
