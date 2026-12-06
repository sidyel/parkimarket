package sn.parkimarket.common.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import sn.parkimarket.common.error.ApiException;

/**
 * Tant qu'un compte doit changer son mot de passe, il ne peut rien faire d'autre : lire son profil,
 * changer le mot de passe, se déconnecter.
 */
class PasswordChangeRequiredFilter extends OncePerRequestFilter {

    static final String PASSWORD_CHANGE_REQUIRED = "PASSWORD_CHANGE_REQUIRED";

    private final HandlerExceptionResolver resolver;

    PasswordChangeRequiredFilter(HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() instanceof JwtAuthenticationToken token
                && Boolean.TRUE.equals(token.getToken().getClaimAsBoolean(TokenClaims.PASSWORD_CHANGE))
                && !allowed(request)) {
            resolver.resolveException(
                    request,
                    response,
                    null,
                    new ApiException(
                            HttpStatus.FORBIDDEN,
                            PASSWORD_CHANGE_REQUIRED,
                            "Changez votre mot de passe avant de continuer."));
            return;
        }
        chain.doFilter(request, response);
    }

    private static boolean allowed(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/api/v1/auth/")
                || path.startsWith("/api/v1/public/")
                || (HttpMethod.GET.matches(request.getMethod()) && path.equals("/api/v1/me"))
                || (HttpMethod.POST.matches(request.getMethod()) && path.equals("/api/v1/me/password"));
    }
}
