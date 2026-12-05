package sn.parkimarket;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.entry;

import java.util.Map;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.ActiveProfiles;

@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
@SpringBootTest
class DatabaseMigrationIT {

    @Autowired
    private JdbcClient jdbc;

    @Test
    void installsTheRequiredExtensions() {
        var extensions =
                jdbc.sql("SELECT extname FROM pg_extension").query(String.class).list();

        assertThat(extensions).contains("btree_gist", "pg_trgm");
    }

    @Test
    void seedsTheLaunchStateOfTheFeatureFlags() {
        Map<String, String> flags = jdbc
                .sql("SELECT key, value FROM settings WHERE key LIKE 'feature.%'")
                .query((rs, row) -> Map.entry(rs.getString("key"), rs.getString("value")))
                .list()
                .stream()
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        assertThat(flags)
                .containsOnly(
                        entry("feature.subscriptions.enabled", "false"),
                        entry("feature.promotions.enabled", "false"),
                        entry("feature.tenders.enabled", "false"),
                        entry("feature.imports.enabled", "false"),
                        entry("feature.payment.secure.enabled", "true"),
                        entry("feature.payment.direct.enabled", "true"));
    }

    @Test
    void fAdm53_auditLogAcceptsAnEntry() {
        int inserted = jdbc.sql("""
                        INSERT INTO audit_logs (action, entity_type, before, after)
                        VALUES ('TEST', 'Setting', '{"enabled": false}'::jsonb, '{"enabled": true}'::jsonb)
                        """).update();

        assertThat(inserted).isEqualTo(1);
    }
}
