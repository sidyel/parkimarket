package sn.parkimarket.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "categories")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Category extends Referential {

    @Column(nullable = false, updatable = false)
    private String slug;

    @Column(nullable = false)
    private int position;

    public Category(String name, String slug, int position) {
        rename(name);
        this.slug = slug;
        this.position = position;
    }
}
