package sn.parkimarket.user.application;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.user.domain.IdentityDocument;
import sn.parkimarket.user.domain.IdentityDocumentType;
import sn.parkimarket.user.domain.IdentityStatus;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.infrastructure.IdentityDocumentRepository;
import sn.parkimarket.user.infrastructure.UserRepository;

/** F-ADM-12 : validation ou refus des pièces par l'administrateur, ou au guichet par l'établissement (F-CLI-05). */
@Service
@RequiredArgsConstructor
@Transactional
public class IdentityReviewService {

    public static final String INVALID_TRANSITION = "INVALID_STATUS_TRANSITION";

    public record File(String name, String contentType, byte[] content) {}

    private final UserRepository users;
    private final IdentityDocumentRepository documents;
    private final IdentityService identity;
    private final IdentityNotices notices;
    private final FileStorage storage;
    private final SettingService settings;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Page<IdentityService.Overview> pending(int page, int size) {
        return documents
                .usersWithStatus(IdentityStatus.EN_ATTENTE, PageRequest.of(page - 1, size))
                .map(this::overview);
    }

    @Transactional(readOnly = true)
    public IdentityService.Overview overview(UUID userId) {
        return identity.overview(userId);
    }

    /** SEC-06 : chaque consultation du fichier est journalisée. */
    public File file(UUID userId, UUID documentId, String ip) {
        IdentityDocument document = current(userId, documentId);
        FileType type = FileType.ofContentType(document.getContentType());
        byte[] content = storage.download(
                document.getPublicId(), type, Duration.ofSeconds(settings.getInt("files.document.link_seconds")));
        audit.record("DOCUMENT_VIEWED", "IDENTITY_DOCUMENT", documentId, null, null, ip);
        return new File(
                document.getType().name().toLowerCase(java.util.Locale.ROOT) + "." + type.getExtension(),
                type.getContentType(),
                content);
    }

    public IdentityService.Overview approve(UUID reviewer, UUID userId, UUID documentId, String ip) {
        IdentityDocument document = current(userId, documentId);
        decide(() -> document.approve(reviewer, clock.instant()));
        finish(userId, "IDENTITY_DOCUMENT_APPROVED", documentId, ip);
        return identity.overview(userId);
    }

    /**
     * F-CLI-05 : l'établissement atteste avoir vu la pièce d'identité et le permis originaux. Les pièces déposées par le
     * client ne changent pas : elles restent à contrôler par l'administrateur, seul à valider pour toute la plateforme.
     */
    public void attestAtCounter(
            UUID reviewer,
            UUID parkingId,
            UUID userId,
            IdentityDocumentType identityType,
            LocalDate licenseExpiresOn,
            String ip) {
        var now = clock.instant();
        documents.save(IdentityDocument.seenAtCounter(userId, identityType, null, reviewer, parkingId, now));
        IdentityDocument license = documents.save(IdentityDocument.seenAtCounter(
                userId, IdentityDocumentType.PERMIS, licenseExpiresOn, reviewer, parkingId, now));
        documents.flush();
        audit.record("IDENTITY_VERIFIED_AT_COUNTER", "IDENTITY_DOCUMENT", license.getId(), null, null, ip);
    }

    public IdentityService.Overview reject(UUID reviewer, UUID userId, UUID documentId, String reason, String ip) {
        IdentityDocument document = current(userId, documentId);
        decide(() -> document.reject(reason.strip(), reviewer, clock.instant()));
        finish(userId, "IDENTITY_DOCUMENT_REJECTED", documentId, ip);
        User user = users.findById(userId).orElseThrow();
        notices.documentRejected(user, document);
        return identity.overview(userId);
    }

    private void finish(UUID userId, String action, UUID documentId, String ip) {
        documents.flush();
        identity.syncVerified(users.findById(userId).orElseThrow());
        audit.record(action, "IDENTITY_DOCUMENT", documentId, null, null, ip);
    }

    private IdentityDocument current(UUID userId, UUID documentId) {
        return documents.findByUserIdAndDeletedAtIsNullOrderByCreatedAt(userId).stream()
                .filter(document -> document.hasFile() && document.getId().equals(documentId))
                .findFirst()
                .orElseThrow(IdentityService::notFound);
    }

    private static void decide(Runnable decision) {
        try {
            decision.run();
        } catch (IllegalStateException ex) {
            throw new ApiException(HttpStatus.CONFLICT, INVALID_TRANSITION, "Cette pièce est déjà contrôlée.");
        }
    }
}
