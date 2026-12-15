package sn.parkimarket.payment.infrastructure;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Événements reçus des agrégateurs : chacun n'est enregistré qu'une fois (SEC-07). */
@Repository
@RequiredArgsConstructor
public class WebhookEvents {

    private final JdbcClient jdbc;

    /** @return {@code false} si cet événement a déjà été reçu : il ne doit pas être traité de nouveau */
    public boolean register(String provider, String eventId, String payload) {
        return jdbc.sql("""
                        INSERT INTO payment_webhook_events (provider, event_id, payload)
                        VALUES (:provider, :event, CAST(:payload AS jsonb))
                        ON CONFLICT (provider, event_id) DO NOTHING
                        """)
                        .param("provider", provider)
                        .param("event", eventId)
                        .param("payload", payload)
                        .update()
                == 1;
    }

    public void processed(String provider, String eventId) {
        jdbc.sql("UPDATE payment_webhook_events SET processed_at = now() WHERE provider = :p AND event_id = :e")
                .param("p", provider)
                .param("e", eventId)
                .update();
    }

    public void failed(String provider, String eventId, String error) {
        jdbc.sql("UPDATE payment_webhook_events SET error = :error WHERE provider = :p AND event_id = :e")
                .param("error", error)
                .param("p", provider)
                .param("e", eventId)
                .update();
    }
}
