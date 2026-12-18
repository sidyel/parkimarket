package sn.parkimarket.tracking.infrastructure;

import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import sn.parkimarket.tracking.application.MetaConversionsGateway;

/** Envoi réel à l'API Conversions de Meta. Le jeton vient de l'environnement, jamais du code ni de la base. */
@Component
@ConditionalOnExpression("!'${app.tracking.meta-capi-token:}'.isEmpty()")
class HttpMetaConversionsGateway implements MetaConversionsGateway {

    private static final String VERSION = "v21.0";

    private final RestClient client;
    private final String token;

    HttpMetaConversionsGateway(RestClient.Builder builder, @Value("${app.tracking.meta-capi-token:}") String token) {
        this.client = builder.baseUrl("https://graph.facebook.com").build();
        this.token = token;
    }

    @Override
    public void send(Event event) {
        Map<String, Object> body = Map.of(
                "event_name", event.name(),
                "event_time", event.when().getEpochSecond(),
                "event_id", event.eventId(),
                "action_source", "website",
                "event_source_url", event.sourceUrl(),
                "user_data", Map.of("external_id", List.of(event.externalIdHash())));
        client.post()
                .uri("/" + VERSION + "/" + event.pixelId() + "/events")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("data", List.of(body), "access_token", token))
                .retrieve()
                .toBodilessEntity();
    }

    @Override
    public void send(Purchase purchase) {
        Map<String, Object> event = Map.of(
                "event_name", "Purchase",
                "event_time", purchase.when().getEpochSecond(),
                "event_id", purchase.eventId(),
                "action_source", "website",
                "event_source_url", purchase.sourceUrl(),
                "user_data", Map.of("external_id", List.of(purchase.externalIdHash())),
                "custom_data", Map.of("currency", "XOF", "value", purchase.value()));
        client.post()
                .uri("/" + VERSION + "/" + purchase.pixelId() + "/events")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("data", List.of(event), "access_token", token))
                .retrieve()
                .toBodilessEntity();
    }
}
