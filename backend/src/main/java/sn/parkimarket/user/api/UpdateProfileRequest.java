package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import sn.parkimarket.user.application.ProfileUpdate;

@Schema(name = "UpdateProfileRequest")
public record UpdateProfileRequest(
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @Size(max = 255) String address,
        @Size(max = 100) String city,
        LocalDate birthDate,
        @NotBlank @Size(max = 10) String locale) {

    ProfileUpdate toUpdate() {
        return new ProfileUpdate(firstName, lastName, address, city, birthDate, locale);
    }
}
