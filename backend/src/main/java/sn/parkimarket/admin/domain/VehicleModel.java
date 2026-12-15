package sn.parkimarket.admin.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "models")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class VehicleModel extends Referential {

    @Column(nullable = false, updatable = false)
    private UUID brandId;

    @Column(nullable = false)
    private UUID categoryId;

    private Short seats;

    public VehicleModel(UUID brandId, UUID categoryId, String name) {
        rename(name);
        this.brandId = brandId;
        this.categoryId = categoryId;
    }

    @Override
    public UUID getParentId() {
        return brandId;
    }

    public void setUsualSeats(Short usualSeats) {
        this.seats = usualSeats;
    }

    public void classify(UUID newCategoryId) {
        this.categoryId = newCategoryId;
    }
}
