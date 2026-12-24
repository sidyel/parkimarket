package sn.parkimarket.admin.application;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.domain.Setting;
import sn.parkimarket.admin.infrastructure.SettingRepository;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;

/** SEO-03 : adresse du site et modèles de titres et de descriptions, modifiables par l'administrateur. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SeoService {

    public static final List<String> PAGES = List.of(
            "home",
            "search_rent",
            "search_sale",
            "listing_rent",
            "listing_sale",
            "parking",
            "content",
            "city_category_rent",
            "city_category_sale");

    private static final int MAX_LENGTH = 300;

    private final SettingRepository settings;
    private final AuditService audit;

    public record Config(String siteUrl, String siteName, Map<String, String> templates) {}

    public Config config() {
        return config(settings.findByKeyIn(keys()).stream()
                .collect(java.util.stream.Collectors.toMap(Setting::getKey, Setting::getValue)));
    }

    /** @param templates clés « page.title » et « page.description » ; les absentes ne changent pas */
    @Transactional
    public Config update(String siteUrl, String siteName, Map<String, String> templates, String ip) {
        Map<String, String> wanted = new LinkedHashMap<>();
        if (siteUrl != null) {
            wanted.put("seo.site_url", siteUrl(siteUrl));
        }
        if (siteName != null) {
            wanted.put("seo.site_name", text(siteName, "siteName"));
        }
        templates.forEach((key, value) -> {
            if (!allTemplateKeys().contains(key)) {
                throw invalid("Modèle inconnu : " + key);
            }
            wanted.put("seo." + key, text(value, key));
        });
        for (Setting setting : settings.lockByKeyIn(wanted.keySet())) {
            String value = wanted.get(setting.getKey());
            if (!value.equals(setting.getValue())) {
                String before = setting.getValue();
                setting.changeText(value);
                settings.saveAndFlush(setting);
                audit.record(
                        "SEO_SETTING_UPDATED",
                        "SETTING",
                        setting.getId(),
                        Map.of("key", setting.getKey(), "value", before),
                        Map.of("key", setting.getKey(), "value", value),
                        ip);
            }
        }
        return config();
    }

    private Config config(Map<String, String> values) {
        Map<String, String> templates = new LinkedHashMap<>();
        for (String key : allTemplateKeys()) {
            templates.put(key, values.getOrDefault("seo." + key, ""));
        }
        return new Config(values.getOrDefault("seo.site_url", ""), values.getOrDefault("seo.site_name", ""), templates);
    }

    private static List<String> allTemplateKeys() {
        List<String> keys = new ArrayList<>();
        for (String page : PAGES) {
            keys.add(page + ".title");
            keys.add(page + ".description");
        }
        return keys;
    }

    private static List<String> keys() {
        List<String> keys = new ArrayList<>(List.of("seo.site_url", "seo.site_name"));
        allTemplateKeys().forEach(key -> keys.add("seo." + key));
        return keys;
    }

    private static String siteUrl(String value) {
        String url = value.strip().replaceAll("/+$", "");
        if (!url.matches("https?://[^\\s/]+")) {
            throw invalid("L'adresse du site doit commencer par http:// ou https://, sans chemin.");
        }
        return url;
    }

    private static String text(String value, String name) {
        String text = value == null ? "" : value.strip();
        if (text.isEmpty() || text.length() > MAX_LENGTH) {
            throw invalid("Le texte « " + name + " » doit faire entre 1 et " + MAX_LENGTH + " caractères.");
        }
        return text;
    }

    private static ApiException invalid(String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, detail);
    }
}
