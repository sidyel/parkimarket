package sn.parkimarket.admin.application;

import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import sn.parkimarket.admin.domain.Feature;
import sn.parkimarket.admin.domain.Setting;
import sn.parkimarket.admin.infrastructure.SettingRepository;
import sn.parkimarket.common.error.ApiException;

/** Modification des drapeaux par l'administrateur (9.7, F-ADM-53). */
@Service
@RequiredArgsConstructor
@Transactional
public class FeatureAdminService {

    public static final String PAYMENT_MODE_REQUIRED = "PAYMENT_MODE_REQUIRED";
    public static final String FEATURE_NOT_IMPLEMENTED = "FEATURE_NOT_IMPLEMENTED";
    static final String AUDIT_ACTION = "FEATURES_UPDATED";
    static final String AUDIT_ENTITY = "FEATURES";

    private final SettingRepository settings;
    private final FeatureService features;
    private final AuditService audit;
    private final ImplementedFeatures implemented;

    /**
     * @param wanted l'état voulu de chaque module
     * @param ip adresse IP de l'appelant, pour le journal
     * @return les modules activés après la modification
     */
    public Set<Feature> update(Map<Feature, Boolean> wanted, String ip) {
        // Lignes verrouillées : deux modifications simultanées ne peuvent pas désactiver à elles deux
        // les deux modes de paiement.
        Map<Feature, Setting> rows = new LinkedHashMap<>();
        for (Setting setting : settings.lockByKeyIn(
                Arrays.stream(Feature.values()).map(Feature::settingKey).toList())) {
            for (Feature feature : Feature.values()) {
                if (feature.settingKey().equals(setting.getKey())) {
                    rows.put(feature, setting);
                }
            }
        }
        Set<Feature> after = EnumSet.noneOf(Feature.class);
        wanted.forEach((feature, enabled) -> {
            if (enabled) {
                after.add(feature);
            }
        });
        for (Feature feature : Feature.values()) {
            Setting row = rows.get(feature);
            boolean alreadyOn = row != null && row.booleanValue();
            if (after.contains(feature) && !alreadyOn && !implemented.isImplemented(feature)) {
                throw new ApiException(
                        HttpStatus.CONFLICT,
                        FEATURE_NOT_IMPLEMENTED,
                        "Ce module sera disponible au lot " + feature.lot() + ".");
            }
        }
        if (!after.contains(Feature.PAYMENT_SECURE) && !after.contains(Feature.PAYMENT_DIRECT)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, PAYMENT_MODE_REQUIRED, "Au moins un mode de paiement doit rester actif.");
        }

        Map<String, Object> changedBefore = new LinkedHashMap<>();
        Map<String, Object> changedAfter = new LinkedHashMap<>();
        for (Feature feature : Feature.values()) {
            Setting row = rows.get(feature);
            boolean enabled = after.contains(feature);
            if (row == null || row.booleanValue() == enabled) {
                continue;
            }
            changedBefore.put(feature.settingKey(), row.booleanValue());
            changedAfter.put(feature.settingKey(), enabled);
            row.changeBooleanValue(enabled);
        }
        if (!changedAfter.isEmpty()) {
            audit.record(AUDIT_ACTION, AUDIT_ENTITY, null, changedBefore, changedAfter, ip);
            // Le cache n'est vidé qu'une fois la modification validée.
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    features.refresh();
                }
            });
        }
        return after;
    }
}
