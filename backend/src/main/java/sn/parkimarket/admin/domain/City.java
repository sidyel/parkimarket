package sn.parkimarket.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "cities")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class City extends Referential {

    @Column(nullable = false, updatable = false)
    private String slug;

    @Column(nullable = false)
    private String region;

    public City(String name, String slug, String region) {
        rename(name);
        this.slug = slug;
        this.region = region;
    }

    public void moveTo(String newRegion) {
        this.region = newRegion;
    }
}
