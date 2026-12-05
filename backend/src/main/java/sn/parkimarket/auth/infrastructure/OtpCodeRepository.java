package sn.parkimarket.auth.infrastructure;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import sn.parkimarket.auth.domain.OtpCode;
import sn.parkimarket.auth.domain.OtpPurpose;

public interface OtpCodeRepository extends JpaRepository<OtpCode, UUID> {

    long countByTargetAndCreatedAtAfter(String target, Instant after);

    List<OtpCode> findByUserIdAndPurposeAndConsumedAtIsNull(UUID userId, OtpPurpose purpose);

    /** Code en cours, verrouillé : des essais simultanés sont comptés un par un (SEC-05). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<OtpCode> findFirstByUserIdAndPurposeAndConsumedAtIsNullOrderByCreatedAtDesc(
            UUID userId, OtpPurpose purpose);

    /** Sérialise les envois vers un même destinataire jusqu'à la fin de la transaction (SEC-04). */
    @Query(value = "SELECT CAST(pg_advisory_xact_lock(hashtext(:target)) AS text)", nativeQuery = true)
    String lockTarget(@Param("target") String target);
}
