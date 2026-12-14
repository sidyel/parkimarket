package sn.parkimarket.user.api;

import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.common.storage.ImageSet;
import sn.parkimarket.user.domain.Role;
import sn.parkimarket.user.domain.User;

@Schema(name = "Me", description = "Compte connecté")
public record MeResponse(
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) UUID id,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String firstName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String lastName,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String phone,
        String email,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean emailVerified,

        @ArraySchema(arraySchema = @Schema(requiredMode = Schema.RequiredMode.REQUIRED))
        List<Role> roles,

        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) boolean mustChangePassword,
        ImageSet avatar,
        String address,
        String city,
        LocalDate birthDate,
        @Schema(requiredMode = Schema.RequiredMode.REQUIRED) String locale) {

    static MeResponse of(User user, ImageSet avatar) {
        return new MeResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getPhone(),
                user.getEmail(),
                user.isEmailVerified(),
                user.getRoles().stream().sorted().toList(),
                user.isMustChangePassword(),
                avatar,
                user.getAddress(),
                user.getCity(),
                user.getBirthDate(),
                user.getLocale());
    }
}
