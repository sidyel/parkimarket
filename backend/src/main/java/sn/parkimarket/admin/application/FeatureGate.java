package sn.parkimarket.admin.application;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;

/** Applique {@link RequiresFeature} avant l'exécution de la route. */
@Component
@RequiredArgsConstructor
public class FeatureGate implements HandlerInterceptor {

    private final FeatureService features;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method) {
            RequiresFeature required =
                    AnnotatedElementUtils.findMergedAnnotation(method.getMethod(), RequiresFeature.class);
            if (required == null) {
                required = AnnotatedElementUtils.findMergedAnnotation(method.getBeanType(), RequiresFeature.class);
            }
            if (required != null && !features.isEnabled(required.value())) {
                throw new ApiException(
                        HttpStatus.NOT_FOUND, ErrorCode.FEATURE_DISABLED, "Cette fonctionnalité n'est pas disponible.");
            }
        }
        return true;
    }
}
