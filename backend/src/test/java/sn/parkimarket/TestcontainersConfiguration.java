package sn.parkimarket;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/** PostgreSQL réel pour les tests d'intégration, même version majeure qu'en local. */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        // La CI prend la même image sur un autre registre (TEST_POSTGRES_IMAGE), sans passer par Docker Hub.
        String image = System.getenv().getOrDefault("TEST_POSTGRES_IMAGE", "postgres:16");
        return new PostgreSQLContainer(DockerImageName.parse(image).asCompatibleSubstituteFor("postgres"));
    }
}
