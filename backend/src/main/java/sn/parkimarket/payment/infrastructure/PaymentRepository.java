package sn.parkimarket.payment.infrastructure;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.payment.domain.Payment;
import sn.parkimarket.payment.domain.PaymentStatus;
import sn.parkimarket.payment.domain.TransactionType;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    /** Verrou jusqu'à la fin de la transaction : deux appels de même clé se font à la file, le second rejoue le premier. */
    @Query(value = "select cast(pg_advisory_xact_lock(hashtextextended(:key, 0)) as text)", nativeQuery = true)
    String lockKey(@Param("key") String key);

    java.util.List<Payment> findByTransactionTypeAndTransactionId(TransactionType type, UUID transactionId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select p from Payment p
            where p.transactionType = :type and p.transactionId = :id
              and p.status = sn.parkimarket.payment.domain.PaymentStatus.EN_ATTENTE_ESPECES
            """)
    java.util.Optional<Payment> lockCash(@Param("type") TransactionType type, @Param("id") UUID id);

    /** Encaissements que le client n'a pas confirmés ni contestés avant l'heure donnée. */
    @Query("""
            select p from Payment p
            where p.status = sn.parkimarket.payment.domain.PaymentStatus.ENCAISSE
              and p.clientConfirmed is null and p.receivedAt <= :before
            order by p.receivedAt
            """)
    java.util.List<Payment> dueForAutoConfirmation(
            @Param("before") java.time.Instant before, org.springframework.data.domain.Pageable page);

    @Query(value = "select nextval('payment_number_seq')", nativeQuery = true)
    long nextNumber();

    Optional<Payment> findByPayerIdAndIdempotencyKey(UUID payerId, String idempotencyKey);

    Optional<Payment> findByReferenceAndPayerId(String reference, UUID payerId);

    List<Payment> findByTransactionTypeAndTransactionIdAndStatus(
            TransactionType type, UUID transactionId, PaymentStatus status);

    /** Verrou : deux événements du même paiement ne se traitent jamais en même temps. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.reference = :reference")
    Optional<Payment> lockByReference(@Param("reference") String reference);
}
