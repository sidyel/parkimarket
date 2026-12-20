package sn.parkimarket.finance.application;

import java.time.Duration;
import java.util.List;
import java.util.Map;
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
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.finance.domain.Settlement;
import sn.parkimarket.finance.infrastructure.SettlementDetails;
import sn.parkimarket.finance.infrastructure.SettlementRepository;

/**
 * La fiche d'un règlement : ce qu'il a soldé et ses justificatifs (F-ADM-33, F-PRO-63). Les justificatifs sont des
 * fichiers privés, remis seulement à l'administrateur et au propriétaire concerné.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class SettlementSheetService {

    private static final Duration LINK_VALIDITY = Duration.ofMinutes(1);

    public record Line(String kind, String reference, long amount) {}

    public record Sheet(
            Settlement settlement, boolean reversed, List<Line> lines, List<SettlementDetails.Document> documents) {}

    public record File(FileType type, byte[] content) {}

    private final SettlementRepository settlements;
    private final SettlementDetails details;
    private final List<TransactionLabels> labels;
    private final FileStorage storage;
    private final DocumentSanitizer sanitizer;
    private final SettingService settings;
    private final AuditService audit;

    /**
     * @param ownerId propriétaire qui demande, ou {@code null} pour l'administrateur
     */
    @Transactional(readOnly = true)
    public Sheet sheet(UUID ownerId, UUID settlementId) {
        Settlement settlement = visible(ownerId, settlementId);
        // Un règlement inverse rouvre ce que l'original avait soldé : il montre les mêmes lignes.
        UUID source =
                settlement.getReversesSettlementId() != null ? settlement.getReversesSettlementId() : settlementId;
        List<SettlementDetails.Line> lines = details.lines(source);
        List<UUID> transactionIds = lines.stream()
                .map(SettlementDetails.Line::transactionId)
                .distinct()
                .toList();
        // Chaque module qui possède des transactions donne les numéros des siennes.
        Map<UUID, String> references = new java.util.HashMap<>();
        labels.forEach(provider -> references.putAll(provider.references(transactionIds)));
        return new Sheet(
                settlement,
                settlements.existsByReversesSettlementId(settlementId),
                lines.stream()
                        .map(line -> new Line(line.kind(), references.get(line.transactionId()), line.amount()))
                        .toList(),
                details.documents(settlementId));
    }

    public void addDocument(UUID adminId, UUID settlementId, byte[] content, String ip) {
        Settlement settlement = visible(null, settlementId);
        DocumentSanitizer.Checked checked = sanitizer.check(
                content,
                new ImageSanitizer.Limits(
                        settings.getInt("files.document.max_bytes"),
                        settings.getInt("files.photo.max_pixels"),
                        settings.getInt("files.document.max_side")));
        String publicId = storage.upload(
                Folders.settlementDocuments(settlement.getOwnerId()),
                checked.content(),
                checked.type(),
                Visibility.PRIVATE);
        Uploads.afterRollback(() -> storage.delete(publicId, checked.type(), Visibility.PRIVATE));
        UUID id = details.addDocument(settlementId, publicId, checked.type().getContentType(), adminId);
        audit.record(
                "SETTLEMENT_DOCUMENT_ADDED",
                "SETTLEMENT",
                settlementId,
                Map.of(),
                Map.of("document", id.toString()),
                ip);
    }

    @Transactional(readOnly = true)
    public File document(UUID ownerId, UUID settlementId, UUID documentId) {
        visible(ownerId, settlementId);
        SettlementDetails.Document document =
                details.document(settlementId, documentId).orElseThrow(SettlementSheetService::notFound);
        FileType type = FileType.ofContentType(document.contentType());
        return new File(type, storage.download(document.publicId(), type, LINK_VALIDITY));
    }

    private Settlement visible(UUID ownerId, UUID settlementId) {
        return settlements
                .findById(settlementId)
                .filter(found -> ownerId == null || found.getOwnerId().equals(ownerId))
                .orElseThrow(SettlementSheetService::notFound);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }
}
