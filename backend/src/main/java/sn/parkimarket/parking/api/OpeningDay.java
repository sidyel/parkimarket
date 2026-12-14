package sn.parkimarket.parking.api;

import com.fasterxml.jackson.annotation.JsonFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.LocalTime;

/** @param day 1 pour lundi */
public record OpeningDay(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) @Min(1) @Max(7)
        int day,

        @Schema(type = "string", example = "08:00") @JsonFormat(pattern = "HH:mm")
        LocalTime opensAt,

        @Schema(type = "string", example = "19:00") @JsonFormat(pattern = "HH:mm")
        LocalTime closesAt,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean closed,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean allDay) {}
