package sn.parkimarket.alert.infrastructure;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import sn.parkimarket.alert.domain.AlertCriteria;
import sn.parkimarket.alert.domain.SearchAlert;
import tools.jackson.databind.json.JsonMapper;

@Repository
@RequiredArgsConstructor
public class SearchAlertRepository {

    private final JdbcClient jdbc;
    private final JsonMapper json;

    private static final String COLUMNS =
            "id, user_id, name, CAST(criteria AS text) AS criteria, stop_token, created_at, checked_at";

    private SearchAlert map(java.sql.ResultSet row, int index) throws java.sql.SQLException {
        return new SearchAlert(
                row.getObject("id", UUID.class),
                row.getObject("user_id", UUID.class),
                row.getString("name"),
                json.readValue(row.getString("criteria"), AlertCriteria.class),
                row.getString("stop_token"),
                row.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
                row.getObject("checked_at", java.time.OffsetDateTime.class).toInstant());
    }

    public SearchAlert insert(UUID userId, String name, AlertCriteria criteria, String token, Instant now) {
        return jdbc.sql("INSERT INTO search_alerts (user_id, name, criteria, stop_token, created_at, checked_at)"
                        + " VALUES (:user, :name, CAST(:criteria AS jsonb), :token, :now, :now) RETURNING " + COLUMNS)
                .param("user", userId)
                .param("name", name)
                .param("criteria", json.writeValueAsString(criteria))
                .param("token", token)
                .param("now", Timestamp.from(now))
                .query(this::map)
                .single();
    }

    public long count(UUID userId) {
        return jdbc.sql("SELECT count(*) FROM search_alerts WHERE user_id = :user")
                .param("user", userId)
                .query(Long.class)
                .single();
    }

    public List<SearchAlert> of(UUID userId) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM search_alerts WHERE user_id = :user ORDER BY created_at, id")
                .param("user", userId)
                .query(this::map)
                .list();
    }

    public List<UUID> usersWithAlerts() {
        return jdbc.sql("SELECT DISTINCT user_id FROM search_alerts")
                .query(UUID.class)
                .list();
    }

    public boolean delete(UUID userId, UUID id) {
        return jdbc.sql("DELETE FROM search_alerts WHERE id = :id AND user_id = :user")
                        .param("id", id)
                        .param("user", userId)
                        .update()
                > 0;
    }

    public boolean deleteByToken(String token) {
        return jdbc.sql("DELETE FROM search_alerts WHERE stop_token = :token")
                        .param("token", token)
                        .update()
                > 0;
    }

    public void checked(UUID id, Instant at) {
        jdbc.sql("UPDATE search_alerts SET checked_at = :at WHERE id = :id")
                .param("at", Timestamp.from(at))
                .param("id", id)
                .update();
    }

    public Optional<LocalDate> lastSent(UUID userId) {
        return jdbc.sql("SELECT last_day FROM search_alert_sends WHERE user_id = :user")
                .param("user", userId)
                .query(LocalDate.class)
                .optional();
    }

    public void sent(UUID userId, LocalDate day) {
        jdbc.sql("INSERT INTO search_alert_sends (user_id, last_day) VALUES (:user, :day)"
                        + " ON CONFLICT (user_id) DO UPDATE SET last_day = :day")
                .param("user", userId)
                .param("day", day)
                .update();
    }

    public void eraseOf(UUID userId) {
        jdbc.sql("DELETE FROM search_alerts WHERE user_id = :user")
                .param("user", userId)
                .update();
        jdbc.sql("DELETE FROM search_alert_sends WHERE user_id = :user")
                .param("user", userId)
                .update();
    }
}
