package sn.parkimarket.report.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.report.domain.Report;
import sn.parkimarket.report.domain.ReportTarget;

public interface ReportRepository extends JpaRepository<Report, UUID> {

    List<Report> findByStatusOrderByCreatedAtDesc(String status, Pageable page);

    boolean existsByReporterIdAndTargetTypeAndTargetIdAndStatus(
            UUID reporterId, ReportTarget type, UUID targetId, String status);

    long countByReporterIdAndCreatedAtAfter(UUID reporterId, Instant since);
}
