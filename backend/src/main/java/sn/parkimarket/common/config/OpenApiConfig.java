package sn.parkimarket.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

    @Bean
    OpenAPI parkiMarketOpenApi() {
        // URL relative : le client généré passe par le proxy de dev ou par Nginx.
        return new OpenAPI()
                .info(new Info().title("API ParkiMarket").version("v1"))
                .servers(List.of(new Server().url("/")));
    }
}
