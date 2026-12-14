package sn.parkimarket.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.OptionalLong;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import sn.parkimarket.common.error.ApiException;

/** SEC-04 : refuse (429) les adresses qui dépassent leur quota de requêtes sur l'API. */
class RequestRateLimitFilter extends OncePerRequestFilter {

    static final String RATE_LIMITED = "RATE_LIMITED";

    private final RequestRateLimiter limiter;
    private final HandlerExceptionResolver resolver;

    RequestRateLimitFilter(RequestRateLimiter limiter, HandlerExceptionResolver resolver) {
        this.limiter = limiter;
        this.resolver = resolver;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        // Les images, en lecture seule et mises en cache, ne comptent pas : une page en affiche des dizaines.
        boolean media = path.equals("/api/v1/public/media") && "GET".equals(request.getMethod());
        return media || !path.startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        // L'adresse du visiteur : Tomcat a déjà lu X-Forwarded-For des seuls relais de confiance.
        OptionalLong wait = limiter.tooMany(request.getRemoteAddr());
        if (wait.isPresent()) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(wait.getAsLong()));
            resolver.resolveException(
                    request,
                    response,
                    null,
                    new ApiException(
                            HttpStatus.TOO_MANY_REQUESTS,
                            RATE_LIMITED,
                            "Trop de requêtes. Réessayez dans quelques instants."));
            return;
        }
        chain.doFilter(request, response);
    }
}
