package sn.parkimarket.admin.application;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import sn.parkimarket.admin.domain.Feature;

/**
 * Ferme une route (ou tout un contrôleur) quand le module est désactivé : réponse 404
 * {@code FEATURE_DISABLED}, comme si la route n'existait pas (9.7). Le masquage côté Angular ne
 * suffit jamais.
 */
@Documented
@Retention(RetentionPolicy.RUNTIME)
@Target({ElementType.TYPE, ElementType.METHOD})
public @interface RequiresFeature {

    Feature value();
}
