package sn.parkimarket.auth.api;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.TestcontainersConfiguration;

/** SEC-04 : derrière un relais du réseau privé, la limite porte sur l'adresse du visiteur. */
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ForwardedAddressIT {

    @LocalServerPort
    private int port;

    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void sec04_countsFailuresPerForwardedVisitorAddress() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(failedLogin("203.0.113.5")).isEqualTo(401);
        }

        assertThat(failedLogin("203.0.113.5")).isEqualTo(429);
        assertThat(failedLogin("203.0.113.9")).isEqualTo(401);
        // Une adresse ajoutée par le visiteur lui-même ne remplace pas celle que le relais a vue.
        assertThat(failedLogin("198.51.100.77, 203.0.113.5")).isEqualTo(429);
    }

    private int failedLogin(String forwardedFor) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/v1/auth/login"))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", forwardedFor)
                .POST(HttpRequest.BodyPublishers.ofString(
                        "{\"identifier\":\"+221771234567\",\"password\":\"Mauvais2026\"}"))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }
}
