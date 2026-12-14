package sn.parkimarket.parking.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReasonedDecisionRequest(
        @NotNull Long version, @NotBlank @Size(max = 500) String reason) {}
