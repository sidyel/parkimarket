package sn.parkimarket.admin.application;

import java.util.UUID;

/** Valeurs saisies pour un élément ; celles qui ne concernent pas son référentiel sont ignorées. */
public record ReferentialData(String name, UUID parentId, UUID categoryId, String region, Short seats) {}
