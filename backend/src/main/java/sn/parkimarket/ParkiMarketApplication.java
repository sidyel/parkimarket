package sn.parkimarket;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

// Pas d'utilisateur en mémoire généré par Spring : les comptes arrivent au lot 1.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
public class ParkiMarketApplication {

    public static void main(String[] args) {
        SpringApplication.run(ParkiMarketApplication.class, args);
    }
}
