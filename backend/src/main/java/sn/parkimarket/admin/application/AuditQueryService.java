package sn.parkimarket.admin.application;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.infrastructure.AuditLogQueryRepository;
import sn.parkimarket.admin.infrastructure.AuditLogQueryRepository.Criteria;
import sn.parkimarket.admin.infrastructure.AuditLogQueryRepository.Row;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.user.application.UserService;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/** F-ADM-53 : qui a fait quoi et quand, avec les valeurs avant et après. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AuditQueryService {

    public static final int DEFAULT_SIZE = 50;
    public static final int MAX_SIZE = 200;

    public record Item(
            UUID id,
            Instant createdAt,
            UUID actorId,
            String actorName,
            String action,
            String entityType,
            UUID entityId,
            Map<String, Object> before,
            Map<String, Object> after,
            String ip) {}

    public record Page(List<Item> items, long total, int page, int pageSize) {}

    private final AuditLogQueryRepository logs;
    private final UserService users;
    private final JsonMapper jsonMapper;

    /**
     * @param page première page : 1
     * @param size nombre de lignes, au plus {@link #MAX_SIZE}
     */
    public Page search(Criteria criteria, int page, int size) {
        if (page < 1 || size < 1 || size > MAX_SIZE) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    ErrorCode.VALIDATION_ERROR,
                    "Page ou taille invalide (1 à " + MAX_SIZE + ").");
        }
        if (criteria.from() != null && criteria.to() != null && !criteria.to().isAfter(criteria.from())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "La fin de la période précède son début.");
        }
        List<Row> rows = logs.page(criteria, size, (long) (page - 1) * size);
        Map<UUID, String> names = users.displayNames(rows.stream()
                .map(Row::actorId)
                .filter(Objects::nonNull)
                .distinct()
                .toList());
        List<Item> items = rows.stream()
                .map(row -> new Item(
                        row.id(),
                        row.createdAt(),
                        row.actorId(),
                        row.actorId() == null ? null : names.get(row.actorId()),
                        row.action(),
                        row.entityType(),
                        row.entityId(),
                        values(row.before()),
                        values(row.after()),
                        row.ip()))
                .toList();
        return new Page(items, logs.count(criteria), page, size);
    }

    private Map<String, Object> values(String json) {
        return json == null ? null : jsonMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
    }
}
