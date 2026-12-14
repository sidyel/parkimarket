package sn.parkimarket.parking.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.parking.application.OwnerProfileService.Profile;
import sn.parkimarket.parking.domain.OpeningHours;
import sn.parkimarket.parking.domain.ServiceType;

/** Le type d'établissement envoyé est ignoré : il ne se modifie pas. */
@Schema(name = "ProfileInput")
public record ProfileRequest(
        @NotNull @Valid EstablishmentRequest information,
        boolean acceptsDirectPayment,
        @NotNull @Size(max = 7) List<@Valid OpeningDay> openingHours,
        @NotNull List<ServiceType> services) {

    Profile toProfile() {
        if (openingHours.stream().map(OpeningDay::day).distinct().count() != openingHours.size()) {
            throw invalid();
        }
        try {
            return new Profile(
                    information.toData(),
                    acceptsDirectPayment,
                    openingHours.stream()
                            .map(day -> new OpeningHours(
                                    day.day(), day.opensAt(), day.closesAt(), day.closed(), day.allDay()))
                            .collect(Collectors.toSet()),
                    Set.copyOf(services));
        } catch (IllegalArgumentException ex) {
            throw invalid();
        }
    }

    private static ApiException invalid() {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Horaires invalides.");
    }
}
