package sn.parkimarket.notification.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.notification.application.NotificationPreferenceService;
import sn.parkimarket.notification.application.NotificationService;

/** F-CLI-55 : centre de notifications et préférences (13.2). Chacun ne voit que les siennes (SEC-03). */
@RestController
@RequestMapping("/api/v1/me")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeNotifications")
public class MeNotificationController {

    private final NotificationService notifications;
    private final NotificationPreferenceService preferences;

    @Schema(name = "NotificationItem")
    public record Item(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String type,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String body,

            String link,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean read,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt) {}

    @Schema(name = "NotificationCenter")
    public record Center(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long unread,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Item> items) {}

    @Schema(name = "NotificationPreferences")
    public record Preferences(
            @NotNull @Schema(description = "SMS pour les événements qui en prévoient")
            Boolean sms,

            @NotNull @Schema(description = "E-mail, si l'adresse est prouvée")
            Boolean email) {}

    @GetMapping(value = "/notifications", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getNotificationCenter", summary = "Mes notifications, les plus récentes d'abord")
    public Center center() {
        UUID user = CurrentUser.id().orElseThrow();
        return new Center(
                notifications.unread(user),
                notifications.latest(user).stream()
                        .map(item -> new Item(
                                item.getId(),
                                item.getType(),
                                item.getTitle(),
                                item.getBody(),
                                item.getLink(),
                                item.getReadAt() != null,
                                item.getCreatedAt()))
                        .toList());
    }

    @PostMapping("/notifications/read-all")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "readAllNotifications")
    public void readAll() {
        notifications.readAll(CurrentUser.id().orElseThrow());
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "readNotification")
    public void read(@PathVariable UUID id) {
        notifications.read(CurrentUser.id().orElseThrow(), id);
    }

    @GetMapping(value = "/notification-preferences", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getNotificationPreferences")
    public Preferences preferences() {
        var chosen = preferences.of(CurrentUser.id().orElseThrow());
        return new Preferences(chosen.sms(), chosen.email());
    }

    @PutMapping(
            value = "/notification-preferences",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "saveNotificationPreferences",
            summary = "Choisir SMS et e-mail ; les messages de sécurité ne se coupent pas")
    public Preferences save(@Valid @RequestBody Preferences input) {
        var saved = preferences.save(CurrentUser.id().orElseThrow(), input.sms(), input.email());
        return new Preferences(saved.sms(), saved.email());
    }
}
