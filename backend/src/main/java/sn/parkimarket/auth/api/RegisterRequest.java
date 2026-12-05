package sn.parkimarket.auth.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import sn.parkimarket.auth.application.RegistrationCommand;

/** F-CLI-01. La force du mot de passe et le numéro sont vérifiés par le service (SEC-01). */
public record RegisterRequest(
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @NotBlank @Size(max = 24) String phone,
        @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 200) String password) {

    RegistrationCommand toCommand() {
        return new RegistrationCommand(firstName, lastName, phone, email, password);
    }

    /** Évite qu'un mot de passe se retrouve dans un journal (SEC-10). */
    @Override
    public String toString() {
        return "RegisterRequest[…]";
    }
}
