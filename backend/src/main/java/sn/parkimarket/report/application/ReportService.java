package sn.parkimarket.report.application;

import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AdminAlertService;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.messaging.application.MessagingService;
import sn.parkimarket.parking.application.ParkingLookup;
import sn.parkimarket.report.domain.Report;
import sn.parkimarket.report.domain.ReportReason;
import sn.parkimarket.report.domain.ReportTarget;
import sn.parkimarket.report.infrastructure.ReportRepository;
import sn.parkimarket.review.application.ReviewService;
import sn.parkimarket.user.application.UserService;

/** F-CLI-53, F-ADM-22 : signaler une annonce, un établissement, un avis, un message ou une personne. */
@Service
@RequiredArgsConstructor
@Transactional
public class ReportService {

    public static final String TOO_MANY = "REPORT_TOO_MANY";

    private final ReportRepository reports;
    private final PublicListingService listings;
    private final ParkingLookup parkings;
    private final ReviewService reviews;
    private final MessagingService messaging;
    private final UserService users;
    private final AdminAlertService alerts;
    private final AuditService audit;
    private final SettingService settings;
    private final Clock clock;

    /** Signaler deux fois la même cible sans réponse de l'administrateur ne crée rien de plus. */
    public Report create(UUID reporterId, ReportTarget type, UUID targetId, ReportReason reason, String details) {
        requireTarget(reporterId, type, targetId);
        if (reports.existsByReporterIdAndTargetTypeAndTargetIdAndStatus(reporterId, type, targetId, "OUVERT")) {
            return reports.findAll().stream()
                    .filter(report -> report.getReporterId().equals(reporterId)
                            && report.getTargetType() == type
                            && report.getTargetId().equals(targetId)
                            && report.isOpen())
                    .findFirst()
                    .orElseThrow();
        }
        long today = reports.countByReporterIdAndCreatedAtAfter(
                reporterId, clock.instant().minus(Duration.ofDays(1)));
        if (today >= settings.getInt("reports.rate_limit_per_day")) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, TOO_MANY, "Trop de signalements aujourd'hui.");
        }
        Report report = reports.save(new Report(reporterId, type, targetId, reason, details));
        alerts.open("REPORT", "REPORT", report.getId(), null, type + " signalé : " + reason);
        return report;
    }

    @Transactional(readOnly = true)
    public List<Report> list(boolean open, int limit) {
        return reports.findByStatusOrderByCreatedAtDesc(open ? "OUVERT" : "TRAITE", PageRequest.of(0, limit));
    }

    /** F-ADM-22 : une décision et une note, tracées au journal d'audit. */
    public Report handle(UUID adminId, UUID id, String note, String ip) {
        Report report = reports.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        try {
            report.handle(adminId, note, clock.instant());
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.CONFLICT, "REPORT_ALREADY_HANDLED", "Ce signalement est déjà traité.");
        }
        alerts.resolve("REPORT", report.getId());
        audit.record("REPORT_HANDLED", "REPORT", report.getId(), null, null, ip);
        return report;
    }

    private void requireTarget(UUID reporterId, ReportTarget type, UUID targetId) {
        boolean found = switch (type) {
            case ANNONCE -> listings.isVisibleListing(targetId);
            case PARKING -> parkings.nameOf(targetId).isPresent();
            case AVIS -> reviews.exists(targetId);
            case MESSAGE -> messaging.takesPart(reporterId, targetId);
            case UTILISATEUR -> users.findById(targetId).isPresent() && !targetId.equals(reporterId);
        };
        if (!found) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
        }
    }
}
