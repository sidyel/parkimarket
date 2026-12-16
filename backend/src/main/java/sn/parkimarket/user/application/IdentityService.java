package sn.parkimarket.user.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.image.DocumentSanitizer;
import sn.parkimarket.common.image.ImageSanitizer;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.user.domain.IdentityDocument;
import sn.parkimarket.user.domain.IdentityDocumentType;
import sn.parkimarket.user.domain.IdentityStatus;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.infrastructure.IdentityDocumentRepository;
import sn.parkimarket.user.infrastructure.UserRepository;

/**
 * Identité du client (F-CLI-05, RG-14). Les pièces ne bloquent jamais une réservation : elles doivent être validées
 * avant la remise du véhicule. Le numéro d'une pièce n'apparaît jamais en entier, ni dans les logs ni dans l'audit.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class IdentityService {

    public static final String INVALID_BIRTH_DATE = ProfileService.INVALID_BIRTH_DATE;
    public static final String INVALID_LICENSE_DATE = "INVALID_LICENSE_DATE";
    public static final String DOCUMENT_EXPIRED = "DOCUMENT_EXPIRED";
    public static final String IDENTITY_NOT_VERIFIED = "IDENTITY_NOT_VERIFIED";
    public static final String LIMIT_REACHED = "LIMIT_REACHED";
    private static final LocalDate OLDEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);

    /** Numéro déjà masqué. */
    public record DocumentView(
            UUID id,
            IdentityDocumentType type,
            String maskedNumber,
            LocalDate expiresOn,
            IdentityStatus status,
            String rejectionReason,
            java.time.Instant createdAt) {}

    public record Overview(
            UUID userId,
            String firstName,
            String lastName,
            LocalDate birthDate,
            LocalDate licenseDate,
            boolean verified,
            List<DocumentView> documents) {}

    public record Driver(LocalDate birthDate, LocalDate licenseDate) {}

    private final UserRepository users;
    private final IdentityDocumentRepository documents;
    private final SettingService settings;
    private final ImageSanitizer images;
    private final DocumentSanitizer documentSanitizer;
    private final FileStorage storage;
    private final AuditService audit;
    private final Clock clock;

    @Transactional(readOnly = true)
    public Overview overview(UUID userId) {
        return overviewOf(user(userId), documents.findByUserIdAndDeletedAtIsNullOrderByCreatedAt(userId));
    }

    @Transactional(readOnly = true)
    public Driver driver(UUID userId) {
        User user = user(userId);
        return new Driver(user.getBirthDate(), user.getLicenseDate());
    }

    /** RG-14 : date de naissance et date du permis ; ce qui n'est pas fourni reste inchangé. */
    public Driver saveDriver(UUID userId, LocalDate birthDate, LocalDate licenseDate) {
        User user = user(userId);
        LocalDate today = today();
        if (birthDate != null && (!birthDate.isBefore(today) || birthDate.isBefore(OLDEST_BIRTH_DATE))) {
            throw bad(INVALID_BIRTH_DATE, "Vérifiez la date de naissance.");
        }
        LocalDate birth = birthDate != null ? birthDate : user.getBirthDate();
        if (licenseDate != null && (licenseDate.isAfter(today) || birth != null && !licenseDate.isAfter(birth))) {
            throw bad(INVALID_LICENSE_DATE, "Vérifiez la date d'obtention du permis.");
        }
        user.changeDriver(
                birthDate != null ? birthDate : user.getBirthDate(),
                licenseDate != null ? licenseDate : user.getLicenseDate());
        return new Driver(user.getBirthDate(), user.getLicenseDate());
    }

    /**
     * Une pièce du même genre remplace la précédente (une pièce d'identité, un permis). L'échéance du permis est
     * obligatoire : un permis expiré est refusé (RG-14).
     */
    public DocumentView addDocument(
            UUID userId, IdentityDocumentType type, String number, LocalDate expiresOn, byte[] content, String ip) {
        User user = user(userId);
        if (type.isLicense() && expiresOn == null) {
            throw bad(ErrorCode.VALIDATION_ERROR, "Indiquez la date de fin de validité du permis.");
        }
        if (expiresOn != null && expiresOn.isBefore(today())) {
            throw bad(DOCUMENT_EXPIRED, "Cette pièce est expirée.");
        }
        if (documents.countByUserIdAndDeletedAtIsNullAndPublicIdIsNotNull(userId)
                >= settings.getInt("identity.max_documents")) {
            throw new ApiException(
                    HttpStatus.CONFLICT, LIMIT_REACHED, "Trop de pièces déposées. Contactez l'assistance.");
        }
        DocumentSanitizer.Checked checked = documentSanitizer.check(
                content,
                new ImageSanitizer.Limits(
                        settings.getInt("files.document.max_bytes"),
                        settings.getInt("files.photo.max_pixels"),
                        settings.getInt("files.document.max_side")));
        String publicId =
                storage.upload(Folders.identity(userId), checked.content(), checked.type(), Visibility.PRIVATE);
        Uploads.afterRollback(() -> storage.delete(publicId, checked.type(), Visibility.PRIVATE));
        documents.findByUserIdAndDeletedAtIsNullOrderByCreatedAt(userId).stream()
                .filter(IdentityDocument::hasFile)
                .filter(document -> document.getType().isLicense() == type.isLicense())
                .forEach(document -> document.replace(clock.instant()));
        IdentityDocument saved = documents.saveAndFlush(new IdentityDocument(
                userId,
                type,
                number == null || number.isBlank() ? null : number.strip(),
                publicId,
                checked.type().getContentType(),
                expiresOn));
        syncVerified(user);
        audit.record("IDENTITY_DOCUMENT_ADDED", "IDENTITY_DOCUMENT", saved.getId(), null, null, ip);
        return view(saved);
    }

    public void removeDocument(UUID userId, UUID documentId, String ip) {
        User user = user(userId);
        documents.findByUserIdAndDeletedAtIsNullOrderByCreatedAt(userId).stream()
                .filter(document -> document.hasFile() && document.getId().equals(documentId))
                .findFirst()
                .orElseThrow(IdentityService::notFound)
                .replace(clock.instant());
        documents.flush();
        syncVerified(user);
        audit.record("IDENTITY_DOCUMENT_REMOVED", "IDENTITY_DOCUMENT", documentId, null, null, ip);
    }

    /** Identité vérifiée par l'administrateur, donc valable sur toute la plateforme. */
    @Transactional(readOnly = true)
    public boolean isVerified(UUID userId) {
        return isVerified(userId, null);
    }

    /**
     * Identité vérifiée pour cet établissement : validée par l'administrateur, ou au guichet de cet établissement
     * seulement. Une pièce d'identité et un permis, non périmés aujourd'hui.
     */
    @Transactional(readOnly = true)
    public boolean isVerified(UUID userId, UUID parkingId) {
        return verified(documents.findByUserIdAndDeletedAtIsNullOrderByCreatedAt(userId), today(), parkingId);
    }

    /** Appelé avant « Véhicule remis » (3.8) : la remise reste refusée tant que l'identité n'est pas validée ici. */
    @Transactional(readOnly = true)
    public void requireVerified(UUID userId, UUID parkingId) {
        if (!isVerified(userId, parkingId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, IDENTITY_NOT_VERIFIED, "L'identité du client n'est pas encore validée.");
        }
    }

    /** Permis déposé et expirant avant cette date : refusé à la réservation (RG-14). */
    @Transactional(readOnly = true)
    public boolean licenseExpiresBefore(UUID userId, LocalDate date) {
        return documents.findByUserIdAndDeletedAtIsNullOrderByCreatedAt(userId).stream()
                .anyMatch(document -> document.getType().isLicense()
                        && document.getExpiresOn() != null
                        && document.getExpiresOn().isBefore(date));
    }

    /** À appeler après toute décision sur une pièce : l'indicateur du compte ne compte que l'administrateur. */
    void syncVerified(User user) {
        user.changeIdentityVerified(
                verified(documents.findByUserIdAndDeletedAtIsNullOrderByCreatedAt(user.getId()), today(), null));
    }

    Overview overviewOf(User user, List<IdentityDocument> current) {
        return new Overview(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getBirthDate(),
                user.getLicenseDate(),
                verified(current, today(), null),
                current.stream()
                        .filter(IdentityDocument::hasFile)
                        .map(IdentityService::view)
                        .toList());
    }

    static boolean verified(List<IdentityDocument> current, LocalDate on, UUID parkingId) {
        boolean identity = current.stream()
                .anyMatch(document -> !document.getType().isLicense() && document.isValidFor(on, parkingId));
        boolean license = current.stream()
                .anyMatch(document -> document.getType().isLicense() && document.isValidFor(on, parkingId));
        return identity && license;
    }

    static DocumentView view(IdentityDocument document) {
        return new DocumentView(
                document.getId(),
                document.getType(),
                IdentityNumbers.mask(document.getNumber()),
                document.getExpiresOn(),
                document.getStatus(),
                document.getRejectionReason(),
                document.getCreatedAt());
    }

    LocalDate today() {
        return LocalDate.now(clock.withZone(BusinessTime.ZONE));
    }

    private User user(UUID userId) {
        return users.findById(userId).filter(User::canSignIn).orElseThrow(IdentityService::notFound);
    }

    static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }

    private static ApiException bad(String code, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, detail);
    }
}
