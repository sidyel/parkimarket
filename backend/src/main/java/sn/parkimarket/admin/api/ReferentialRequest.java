package sn.parkimarket.admin.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import sn.parkimarket.admin.application.ReferentialData;

@Schema(name = "ReferentialInput")
public record ReferentialRequest(
        @NotBlank @Size(max = 80) String name,
        UUID parentId,
        UUID categoryId,
        @Size(max = 80) String region,
        @Min(1) @Max(100) Short seats) {

    ReferentialData toData() {
        return new ReferentialData(name, parentId, categoryId, region, seats);
    }
}
