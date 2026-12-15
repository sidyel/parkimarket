package sn.parkimarket.admin.application;

import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.domain.Setting;
import sn.parkimarket.admin.infrastructure.SettingRepository;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Lecture des paramètres modifiables par l'administrateur : aucun seuil ni délai n'est écrit dans le
 * code. Les valeurs de départ viennent des migrations ; un paramètre absent est une erreur
 * d'installation.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettingService {

    private final SettingRepository settings;
    private final JsonMapper jsonMapper;

    public int getInt(String key) {
        return Integer.parseInt(value(key).trim());
    }

    public boolean getBoolean(String key) {
        return Boolean.parseBoolean(value(key).trim());
    }

    public List<String> getStringList(String key) {
        return jsonMapper.readValue(value(key), new TypeReference<List<String>>() {});
    }

    /** @return vide si le paramètre n'est pas renseigné */
    public Optional<String> getText(String key) {
        return Optional.of(value(key).strip()).filter(text -> !text.isEmpty());
    }

    private String value(String key) {
        return settings.findByKeyIn(List.of(key)).stream()
                .findFirst()
                .map(Setting::getValue)
                .orElseThrow(() -> new IllegalStateException("Paramètre manquant : " + key));
    }
}
