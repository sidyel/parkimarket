package sn.parkimarket.map.application;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;

/** F-CLI-13 : réglages de la carte, tous lus dans la base (clé, modèle de tuiles, attribution, centre). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MapConfigService {

    private final SettingService settings;

    public record Config(String tileUrl, String attribution, double centerLat, double centerLng) {}

    /** @return vide tant qu'aucune clé n'est renseignée : la carte reste fermée et aucune tuile n'est demandée */
    public Optional<Config> current() {
        return settings.getText("map.api_key")
                .map(key -> new Config(
                        settings.getText("map.tile_url").orElseThrow().replace("{key}", key),
                        settings.getText("map.attribution").orElse(""),
                        Double.parseDouble(settings.getText("map.center_lat").orElse("14.7167")),
                        Double.parseDouble(settings.getText("map.center_lng").orElse("-17.4677"))));
    }
}
