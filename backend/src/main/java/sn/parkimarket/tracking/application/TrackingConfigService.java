package sn.parkimarket.tracking.application;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;

/**
 * Ce que le navigateur a le droit de charger (MKT-01, MKT-10). Un identifiant n'est publié que si son drapeau est
 * activé et qu'il est renseigné. Jamais le jeton de l'API Conversions.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TrackingConfigService {

    public record Google(String gtmId, String ga4Id) {}

    public record Meta(String pixelId) {}

    public record Config(Google google, Meta meta) {}

    private final SettingService settings;

    public Config current() {
        return new Config(google().orElse(null), meta().orElse(null));
    }

    public Optional<Google> google() {
        if (!settings.getBoolean("tracking.google")) {
            return Optional.empty();
        }
        String gtm = settings.getText("tracking.gtm_id").orElse(null);
        String ga4 = settings.getText("tracking.ga4_id").orElse(null);
        return gtm == null && ga4 == null ? Optional.empty() : Optional.of(new Google(gtm, ga4));
    }

    public Optional<Meta> meta() {
        if (!settings.getBoolean("tracking.meta")) {
            return Optional.empty();
        }
        return settings.getText("tracking.meta_pixel_id").map(Meta::new);
    }
}
