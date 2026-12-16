package sn.parkimarket.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import sn.parkimarket.common.persistence.BaseEntity;

/** F-PRO-06 : où reverser (Wave, Orange Money, Free Money ou virement). Facultatif. */
@Entity
@Table(name = "payout_accounts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PayoutAccount extends BaseEntity {

    @Column(nullable = false, updatable = false)
    private UUID ownerId;

    @Column(nullable = false)
    private String method;

    @Column(nullable = false)
    private String account;

    private String holderName;

    public PayoutAccount(UUID ownerId, String method, String account, String holderName) {
        this.ownerId = ownerId;
        change(method, account, holderName);
    }

    public final void change(String method, String account, String holderName) {
        this.method = method;
        this.account = account;
        this.holderName = holderName;
    }
}
