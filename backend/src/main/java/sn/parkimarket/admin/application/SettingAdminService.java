package sn.parkimarket.admin.application;

import java.math.BigDecimal;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.domain.Setting;
import sn.parkimarket.admin.domain.SettingType;
import sn.parkimarket.admin.infrastructure.SettingRepository;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Paramètres généraux (F-ADM-50). Les modules (`feature.`) et le référencement (`seo.`) ont leur propre
 * écran et n'apparaissent pas ici. Un changement s'applique tout de suite : les services lisent la base.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SettingAdminService {

    /** Réglages gérés ailleurs. */
    static final List<String> MANAGED_ELSEWHERE = List.of("feature.", "seo.");

    private static final int MAX_TEXT = 2_000;

    private static final Set<String> CANCELLATION_POLICIES = Set.of("SOUPLE", "MODEREE", "STRICTE");

    public record Entry(String key, String value, SettingType type, String description) {}

    private final SettingRepository settings;
    private final AuditService audit;
    private final JsonMapper jsonMapper;

    public List<Entry> list() {
        return settings.findAll().stream()
                .filter(setting -> !managedElsewhere(setting.getKey()))
                .sorted(Comparator.comparing(Setting::getKey))
                .map(SettingAdminService::entry)
                .toList();
    }

    /** Tout ou rien : une valeur refusée n'en change aucune autre. */
    @Transactional
    public List<Entry> update(Map<String, String> values, String ip) {
        List<Setting> locked = settings.lockByKeyIn(values.keySet());
        Map<String, Setting> byKey = new LinkedHashMap<>();
        locked.forEach(setting -> byKey.put(setting.getKey(), setting));
        for (Map.Entry<String, String> change : values.entrySet()) {
            Setting setting = byKey.get(change.getKey());
            if (setting == null || managedElsewhere(change.getKey())) {
                throw invalid("Paramètre inconnu : " + change.getKey());
            }
            check(setting, change.getValue());
        }
        for (Map.Entry<String, String> change : values.entrySet()) {
            Setting setting = byKey.get(change.getKey());
            String value = normalized(setting.getType(), change.getValue());
            if (!value.equals(setting.getValue())) {
                String before = setting.getValue();
                setting.changeValue(value);
                settings.saveAndFlush(setting);
                audit.record(
                        "SETTING_UPDATED",
                        "SETTING",
                        setting.getId(),
                        Map.of("key", setting.getKey(), "value", before),
                        Map.of("key", setting.getKey(), "value", value),
                        ip);
            }
        }
        return list();
    }

    private void check(Setting setting, String raw) {
        String value = raw == null ? "" : raw.strip();
        String key = setting.getKey();
        boolean valid = switch (setting.getType()) {
            case BOOLEAN -> value.equals("true") || value.equals("false");
            case INTEGER -> isNumber(value, false);
            case DECIMAL -> isNumber(value, true);
            case STRING -> value.length() <= MAX_TEXT;
            case JSON -> isJson(value);
        };
        if (!valid) {
            throw invalid("Valeur refusée pour " + key + " (" + setting.getType() + ").");
        }
        if (key.endsWith("_percent") && new BigDecimal(value).compareTo(BigDecimal.valueOf(100)) > 0) {
            throw invalid("Un pourcentage ne peut pas dépasser 100 : " + key);
        }
        if (key.equals("rental.default_cancellation_policy") && !CANCELLATION_POLICIES.contains(value)) {
            throw invalid("Politique d'annulation inconnue : " + value);
        }
    }

    private static String normalized(SettingType type, String raw) {
        String value = raw == null ? "" : raw.strip();
        return type == SettingType.DECIMAL || type == SettingType.INTEGER
                ? new BigDecimal(value).toPlainString()
                : value;
    }

    private static boolean isNumber(String value, boolean decimal) {
        try {
            BigDecimal number = new BigDecimal(value);
            return number.signum() >= 0 && (decimal || number.scale() <= 0);
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private boolean isJson(String value) {
        try {
            jsonMapper.readTree(value);
            return !value.isEmpty();
        } catch (RuntimeException ex) {
            return false;
        }
    }

    private static boolean managedElsewhere(String key) {
        return MANAGED_ELSEWHERE.stream().anyMatch(key::startsWith);
    }

    private static Entry entry(Setting setting) {
        return new Entry(setting.getKey(), setting.getValue(), setting.getType(), setting.getDescription());
    }

    private static ApiException invalid(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, detail);
    }
}
