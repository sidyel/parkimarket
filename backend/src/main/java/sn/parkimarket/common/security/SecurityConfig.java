package sn.parkimarket.common.security;

import jakarta.servlet.DispatcherType;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * Seules les routes publiques sont ouvertes ; tout le reste exige un jeton d'accès valide (SEC-02,
 * SEC-03).
 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
@EnableConfigurationProperties(CorsProperties.class)
public class SecurityConfig {

    private static final String[] PUBLIC_PATHS = {
        "/api/v1/public/**",
        // SEC-07 : routes publiques, protégées par la signature du fournisseur.
        "/api/v1/webhooks/payments/*",
        "/actuator/health",
        "/api/v1/auth/register",
        "/api/v1/auth/verify-otp",
        "/api/v1/auth/resend-otp",
        "/api/v1/auth/login",
        "/api/v1/auth/refresh",
        "/api/v1/auth/logout",
        "/api/v1/auth/forgot-password",
        "/api/v1/auth/reset-password"
    };

    /** Ouverts seulement quand la documentation est activée, c'est-à-dire en développement. */
    private static final String[] API_DOCS_PATHS = {
        "/v3/api-docs/**", "/v3/api-docs.yaml", "/swagger-ui", "/swagger-ui.html", "/swagger-ui/**"
    };

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver,
            ObjectProvider<RequestRateLimiter> rateLimiter,
            AccountStates accounts,
            @Value("${springdoc.api-docs.enabled:false}") boolean apiDocsEnabled)
            throws Exception {
        String[] openPaths = apiDocsEnabled
                ? Stream.concat(Arrays.stream(PUBLIC_PATHS), Arrays.stream(API_DOCS_PATHS))
                        .toArray(String[]::new)
                : PUBLIC_PATHS;
        RequestRateLimiter limiter = rateLimiter.getIfAvailable();
        if (limiter == null) {
            log.warn("Limitation de débit désactivée (app.rate-limit.enabled) : réservé aux tests (SEC-04)");
        } else {
            http.addFilterBefore(new RequestRateLimitFilter(limiter, resolver), BearerTokenAuthenticationFilter.class);
        }
        return http
                // Sans session : les requêtes s'authentifient par l'en-tête Authorization. Le seul
                // cookie, celui de renouvellement, est SameSite=Strict (11.1).
                .csrf(AbstractHttpConfigurer::disable)
                .cors(cors -> {})
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.dispatcherTypeMatchers(DispatcherType.ERROR)
                        .permitAll()
                        .requestMatchers(openPaths)
                        .permitAll()
                        .requestMatchers("/api/v1/admin/**")
                        .hasRole("ADMIN")
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(
                        server -> server.jwt(jwt -> jwt.jwtAuthenticationConverter(new TokenAuthorities(accounts)))
                                .authenticationEntryPoint((request, response, ex) ->
                                        resolver.resolveException(request, response, null, ex)))
                .addFilterAfter(new PasswordChangeRequiredFilter(resolver), BearerTokenAuthenticationFilter.class)
                // Les refus passent par GlobalExceptionHandler pour garder le format RFC 7807.
                .exceptionHandling(errors -> errors.authenticationEntryPoint(
                                (request, response, ex) -> resolver.resolveException(request, response, null, ex))
                        .accessDeniedHandler(
                                (request, response, ex) -> resolver.resolveException(request, response, null, ex)))
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(properties.allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of(
                HttpHeaders.AUTHORIZATION,
                HttpHeaders.CONTENT_TYPE,
                HttpHeaders.ACCEPT,
                HttpHeaders.ACCEPT_LANGUAGE,
                "Idempotency-Key"));
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
