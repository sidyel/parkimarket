package sn.parkimarket.auth.application;

public record RegistrationCommand(String firstName, String lastName, String phone, String email, String password) {

    /** Évite qu'un mot de passe se retrouve dans un journal (SEC-10). */
    @Override
    public String toString() {
        return "RegistrationCommand[…]";
    }
}
