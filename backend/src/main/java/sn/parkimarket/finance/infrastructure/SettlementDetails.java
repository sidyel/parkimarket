package sn.parkimarket.finance.infrastructure;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Lignes soldées et justificatifs d'un règlement (F-ADM-33). */
@Repository
@RequiredArgsConstructor
public class SettlementDetails {

    public record Line(String kind, UUID transactionId, long amount) {}

    public record Document(UUID id, String publicId, String contentType, Instant createdAt) {}

    private final JdbcClient jdbc;

    public void addLine(UUID settlementId, String kind, String transactionType, UUID transactionId, long amount) {
        jdbc.sql("""
                        INSERT INTO settlement_lines (settlement_id, kind, transaction_type, transaction_id, amount)
                        VALUES (:settlement, :kind, :type, :transaction, :amount)
                        """)
                .param("settlement", settlementId)
                .param("kind", kind)
                .param("type", transactionType)
                .param("transaction", transactionId)
                .param("amount", amount)
                .update();
    }

    public List<Line> lines(UUID settlementId) {
        return jdbc.sql("""
                        SELECT kind, transaction_id, amount FROM settlement_lines
                        WHERE settlement_id = :id ORDER BY kind DESC, amount DESC, id
                        """).param("id", settlementId).query(Line.class).list();
    }

    public UUID addDocument(UUID settlementId, String publicId, String contentType, UUID by) {
        return jdbc.sql("""
                        INSERT INTO settlement_documents (settlement_id, public_id, content_type, created_by)
                        VALUES (:settlement, :publicId, :contentType, :by) RETURNING id
                        """)
                .param("settlement", settlementId)
                .param("publicId", publicId)
                .param("contentType", contentType)
                .param("by", by)
                .query(UUID.class)
                .single();
    }

    public List<Document> documents(UUID settlementId) {
        return jdbc.sql("""
                        SELECT id, public_id, content_type, created_at FROM settlement_documents
                        WHERE settlement_id = :id ORDER BY created_at, id
                        """).param("id", settlementId).query(Document.class).list();
    }

    public Optional<Document> document(UUID settlementId, UUID documentId) {
        return jdbc.sql("""
                        SELECT id, public_id, content_type, created_at FROM settlement_documents
                        WHERE settlement_id = :settlement AND id = :id
                        """)
                .param("settlement", settlementId)
                .param("id", documentId)
                .query(Document.class)
                .optional();
    }
}
