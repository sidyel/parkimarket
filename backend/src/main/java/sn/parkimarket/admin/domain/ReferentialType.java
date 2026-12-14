package sn.parkimarket.admin.domain;

import java.util.Arrays;
import java.util.Optional;

/** Les six référentiels (F-ADM-23) et leur nom dans les adresses de l'API. */
public enum ReferentialType {
    CATEGORIES("categories"),
    BRANDS("brands"),
    MODELS("models"),
    CITIES("cities"),
    DISTRICTS("districts"),
    EQUIPMENTS("equipments");

    private final String path;

    ReferentialType(String path) {
        this.path = path;
    }

    public static Optional<ReferentialType> fromPath(String path) {
        return Arrays.stream(values()).filter(type -> type.path.equals(path)).findFirst();
    }
}
