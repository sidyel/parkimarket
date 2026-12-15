package sn.parkimarket.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Paramètre modifiable par l'administrateur (cahier des charges 10.5). */
@Entity
@Table(name = "settings")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Setting extends BaseEntity {

    @Column(nullable = false, unique = true, updatable = false)
    private String key;

    @Column(nullable = false, columnDefinition = "text")
    private String value;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SettingType type;

    @Column(columnDefinition = "text")
    private String description;

    public Setting(String key, String value, SettingType type, String description) {
        this.key = key;
        this.value = value;
        this.type = type;
        this.description = description;
    }

    public void changeBooleanValue(boolean enabled) {
        if (type != SettingType.BOOLEAN) {
            throw new IllegalStateException("Paramètre non booléen : " + key);
        }
        this.value = Boolean.toString(enabled);
    }

    /** La valeur est déjà contrôlée selon le type par l'appelant (F-ADM-50). */
    public void changeValue(String value) {
        this.value = value;
    }

    public void changeText(String text) {
        if (type != SettingType.STRING) {
            throw new IllegalStateException("Paramètre non textuel : " + key);
        }
        this.value = text;
    }

    public boolean booleanValue() {
        return type == SettingType.BOOLEAN && Boolean.parseBoolean(value);
    }
}
