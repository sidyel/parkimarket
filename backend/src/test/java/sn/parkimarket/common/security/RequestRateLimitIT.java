package sn.parkimarket.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;
import sn.parkimarket.MutableClock;
import sn.parkimarket.TestcontainersConfiguration;

/** SEC-04 : 300 requêtes par minute et par adresse IP (seuil réglable dans les réglages). */
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, RequestRateLimitIT.TimeConfiguration.class})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = "app.rate-limit.enabled=true")
class RequestRateLimitIT {

    private static final String FEATURES = "/api/v1/public/features";
    private static final String SETTING = "security.requests.max_per_minute";

    @TestConfiguration(proxyBeanMethods = false)
    static class TimeConfiguration {

        @Bean
        @Primary
        MutableClock testClock() {
            return new MutableClock(Instant.parse("2026-12-05T10:00:00Z"));
        }
    }

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcClient jdbc;

    @Autowired
    private MutableClock clock;

    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void lowThreshold() {
        threshold(5);
    }

    @AfterEach
    void defaultThreshold() {
        threshold(300);
    }

    @Test
    void sec04_launchValueIsThreeHundredPerMinute() {
        defaultThreshold();
        assertThat(jdbc.sql("SELECT value FROM settings WHERE key = :key")
                        .param("key", SETTING)
                        .query(String.class)
                        .single())
                .isEqualTo("300");
    }

    @Test
    void sec04_refusesAnAddressBeyondItsQuotaWithRetryAfter() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(get(FEATURES, "203.0.113.10").statusCode()).isEqualTo(200);
        }

        HttpResponse<String> refused = get(FEATURES, "203.0.113.10");
        assertThat(refused.statusCode()).isEqualTo(429);
        assertThat(refused.body()).contains("RATE_LIMITED");
        assertThat(Long.parseLong(refused.headers().firstValue("Retry-After").orElseThrow()))
                .isBetween(1L, 61L);
    }

    @Test
    void sec04_countsEachVisitorAddressApart() throws Exception {
        for (int i = 0; i < 6; i++) {
            get(FEATURES, "203.0.113.20");
        }

        assertThat(get(FEATURES, "203.0.113.20").statusCode()).isEqualTo(429);
        assertThat(get(FEATURES, "203.0.113.21").statusCode()).isEqualTo(200);
        // Une adresse ajoutée par le visiteur ne remplace pas celle que le relais a vue.
        assertThat(get(FEATURES, "198.51.100.1, 203.0.113.20").statusCode()).isEqualTo(429);
    }

    @Test
    void sec04_countsFromTheRightRequestsAlsoWhenTheyAreAnswered() throws Exception {
        for (int i = 0; i < 5; i++) {
            assertThat(get("/api/v1/me", "203.0.113.30").statusCode()).isEqualTo(401);
        }

        assertThat(get("/api/v1/me", "203.0.113.30").statusCode()).isEqualTo(429);
    }

    @Test
    void sec04_allowsAgainOnceTheMinuteHasPassed() throws Exception {
        for (int i = 0; i < 6; i++) {
            get(FEATURES, "203.0.113.40");
        }
        assertThat(get(FEATURES, "203.0.113.40").statusCode()).isEqualTo(429);

        clock.advance(Duration.ofMinutes(1));

        assertThat(get(FEATURES, "203.0.113.40").statusCode()).isEqualTo(200);
    }

    @Test
    void sec04_aNewThresholdAppliesAtOnce() throws Exception {
        for (int i = 0; i < 6; i++) {
            get(FEATURES, "203.0.113.50");
        }
        assertThat(get(FEATURES, "203.0.113.50").statusCode()).isEqualTo(429);

        threshold(50);

        assertThat(get(FEATURES, "203.0.113.50").statusCode()).isEqualTo(200);
    }

    @Test
    void sec04_leavesTheHealthCheckAlone() throws Exception {
        for (int i = 0; i < 10; i++) {
            assertThat(get("/actuator/health", "203.0.113.60").statusCode()).isEqualTo(200);
        }
    }

    private void threshold(int value) {
        jdbc.sql("UPDATE settings SET value = :value WHERE key = :key")
                .param("value", Integer.toString(value))
                .param("key", SETTING)
                .update();
    }

    private HttpResponse<String> get(String path, String forwardedFor) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("X-Forwarded-For", forwardedFor)
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
