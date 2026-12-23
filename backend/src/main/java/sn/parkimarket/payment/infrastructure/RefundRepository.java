package sn.parkimarket.payment.infrastructure;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.payment.domain.Refund;

public interface RefundRepository extends JpaRepository<Refund, UUID> {

    List<Refund> findByPaymentId(UUID paymentId);

    /** Remboursement demandé ou échoué : l'argent n'est pas encore revenu à la personne. */
    @org.springframework.data.jpa.repository.Query("""
            select count(r) > 0 from Refund r, Payment p
            where p.id = r.paymentId and p.payerId = :payer and r.status in ('DEMANDE', 'ECHOUE')
            """)
    boolean unpaidFor(@org.springframework.data.repository.query.Param("payer") UUID payer);
}
