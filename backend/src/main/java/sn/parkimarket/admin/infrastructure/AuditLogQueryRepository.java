package sn.parkimarket.admin.infrastructure;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Consultation du journal d'audit (F-ADM-53) : filtres facultatifs et pages, du plus récent au plus ancien. */
@Repository
@RequiredArgsConstructor
public class AuditLogQueryRepository {

    public record Criteria(UUID actorId, String action, String entityType, Instant from, Instant to) {}

    /** Les valeurs avant et après sont du JSON en texte. */
    public record Row(
            UUID id,
            Instant createdAt,
            UUID actorId,
            String action,
            String entityType,
            UUID entityId,
            String before,
            String after,
            String ip) {}

    private final JdbcClient jdbc;

    public long count(Criteria criteria) {
        Map<String, Object> params = new HashMap<>();
        return jdbc.sql("SELECT count(*) FROM audit_logs" + where(criteria, params))
                .params(params)
                .query(Long.class)
                .single();
    }

    public List<Row> page(Criteria criteria, int limit, long offset) {
        Map<String, Object> params = new HashMap<>();
        String where = where(criteria, params);
        params.put("limit", limit);
        params.put("offset", offset);
        return jdbc.sql("""
                        SELECT id, created_at, actor_id, action, entity_type, entity_id,
                               before::text AS before, after::text AS after, ip
                        FROM audit_logs
                        """ + where + " ORDER BY created_at DESC, id LIMIT :limit OFFSET :offset")
                .params(params)
                .query(Row.class)
                .list();
    }

    private static String where(Criteria criteria, Map<String, Object> params) {
        StringBuilder where = new StringBuilder(" WHERE true");
        if (criteria.actorId() != null) {
            where.append(" AND actor_id = :actor");
            params.put("actor", criteria.actorId());
        }
        if (criteria.action() != null) {
            where.append(" AND action ILIKE :action");
            params.put("action", "%" + escape(criteria.action()) + "%");
        }
        if (criteria.entityType() != null) {
            where.append(" AND entity_type ILIKE :entityType");
            params.put("entityType", "%" + escape(criteria.entityType()) + "%");
        }
        if (criteria.from() != null) {
            where.append(" AND created_at >= :from");
            params.put("from", OffsetDateTime.ofInstant(criteria.from(), ZoneOffset.UTC));
        }
        if (criteria.to() != null) {
            where.append(" AND created_at < :to");
            params.put("to", OffsetDateTime.ofInstant(criteria.to(), ZoneOffset.UTC));
        }
        return where.toString();
    }

    private static String escape(String text) {
        return text.strip().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
