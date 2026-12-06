package sn.parkimarket.auth.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** Nouvelle adresse en attente de son code. */
@Entity
@Table(name = "email_changes")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EmailChange extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID userId;

    @Column(nullable = false)
    private String newEmail;

    public EmailChange(UUID userId, String newEmail) {
        this.userId = userId;
        this.newEmail = newEmail;
    }

    public void retarget(String email) {
        this.newEmail = email;
    }
}
