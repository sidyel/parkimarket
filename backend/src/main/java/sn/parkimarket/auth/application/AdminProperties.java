package sn.parkimarket.auth.application;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Premier administrateur, fourni par l'environnement (ADMIN_PHONE, ADMIN_PASSWORD). */
@ConfigurationProperties("app.admin")
public record AdminProperties(String phone, String password) {

    boolean provided() {
        return phone != null && !phone.isBlank() && password != null && !password.isBlank();
    }

    /** Le mot de passe ne doit jamais apparaître dans un journal (SEC-10). */
    @Override
    public String toString() {
        return "AdminProperties[…]";
    }
}
