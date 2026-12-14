package sn.parkimarket.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "districts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class District extends Referential {

    @Column(nullable = false, updatable = false)
    private UUID cityId;

    @Column(nullable = false, updatable = false)
    private String slug;

    public District(UUID cityId, String name, String slug) {
        rename(name);
        this.cityId = cityId;
        this.slug = slug;
    }

    @Override
    public UUID getParentId() {
        return cityId;
    }
}
