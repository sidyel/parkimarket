package sn.parkimarket.user.infrastructure;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import sn.parkimarket.common.security.AccountStates;

/** Une seule requête légère par requête connectée : statut et rôles, sans charger le compte. */
@Component
@RequiredArgsConstructor
class JdbcAccountStates implements AccountStates {

    private final JdbcClient jdbc;

    @Override
    public Optional<AccountState> find(UUID userId) {
        List<Row> rows = jdbc.sql("""
                        SELECT u.status = 'ACTIF' AND u.deleted_at IS NULL AS active, r.role
                        FROM users u LEFT JOIN user_roles r ON r.user_id = u.id
                        WHERE u.id = :id
                        """)
                .param("id", userId)
                .query((result, index) -> new Row(result.getBoolean("active"), result.getString("role")))
                .list();
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        Set<String> roles = new HashSet<>();
        rows.stream().filter(row -> row.role() != null).forEach(row -> roles.add(row.role()));
        return Optional.of(new AccountState(rows.getFirst().active(), Set.copyOf(roles)));
    }

    private record Row(boolean active, String role) {}
}
