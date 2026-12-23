package sn.parkimarket.user.application;

import java.time.Clock;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.user.domain.IdentityDocument;
import sn.parkimarket.user.infrastructure.IdentityDocumentRepository;

/** F-CLI-06 : les fichiers des pièces d'identité sont supprimés, le numéro effacé. */
@Component
@RequiredArgsConstructor
class IdentityEraser implements AccountEraser {

    private final IdentityDocumentRepository documents;
    private final JdbcClient jdbc;
    private final FileStorage storage;
    private final Clock clock;

    @Override
    public void erase(UUID userId) {
        documents.findByUserId(userId).stream()
                .filter(IdentityDocument::hasFile)
                .forEach(document -> storage.delete(
                        document.getPublicId(), FileType.ofContentType(document.getContentType()), Visibility.PRIVATE));
        jdbc.sql(
                        "UPDATE identity_documents SET number = NULL, deleted_at = COALESCE(deleted_at, :now) WHERE user_id = :id")
                .param("now", java.sql.Timestamp.from(clock.instant()))
                .param("id", userId)
                .update();
    }
}
