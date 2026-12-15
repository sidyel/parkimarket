package sn.parkimarket.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import java.time.Instant;
import java.util.UUID;
import lombok.Getter;
import sn.parkimarket.common.persistence.BaseEntity;

/** Élément d'un référentiel (F-ADM-23), supprimé logiquement (RG-05). */
@Getter
@MappedSuperclass
public abstract class Referential extends BaseEntity {

    @Column(nullable = false)
    private String name;

    private Instant deletedAt;

    public void rename(String newName) {
        this.name = newName;
    }

    public void delete(Instant when) {
        this.deletedAt = when;
    }

    /** Adresse lisible (SEO-02), fixée à la création pour que les liens restent valables. */
    public String getSlug() {
        return null;
    }

    /** Marque d'un modèle, ville d'un quartier. */
    public UUID getParentId() {
        return null;
    }

    public UUID getCategoryId() {
        return null;
    }

    public String getRegion() {
        return null;
    }

    /** Nombre de places habituel d'un modèle. */
    public Short getSeats() {
        return null;
    }
}
