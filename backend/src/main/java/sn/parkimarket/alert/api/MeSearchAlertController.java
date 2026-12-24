package sn.parkimarket.alert.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.alert.application.SearchAlertService;
import sn.parkimarket.alert.domain.AlertCriteria;
import sn.parkimarket.alert.domain.SearchAlert;
import sn.parkimarket.common.security.CurrentUser;

/** F-CLI-17 : mes alertes de recherche (10 au plus). */
@RestController
@RequestMapping("/api/v1/me/search-alerts")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeSearchAlerts")
public class MeSearchAlertController {

    private final SearchAlertService alerts;

    @Schema(name = "SearchAlertRequest")
    public record Request(
            @Size(max = 80) @Schema(description = "Facultatif : sinon un résumé des critères")
            String name,

            @NotNull @Valid AlertCriteria criteria) {}

    @Schema(name = "SearchAlertItem")
    public record Response(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            AlertCriteria criteria,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt) {

        static Response of(SearchAlert alert) {
            return new Response(alert.id(), alert.name(), alert.criteria(), alert.createdAt());
        }
    }

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMySearchAlerts")
    public List<Response> list() {
        return alerts.mine(user()).stream().map(Response::of).toList();
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(operationId = "createSearchAlert")
    public Response create(@Valid @RequestBody Request request) {
        return Response.of(alerts.create(user(), request.name(), request.criteria()));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "deleteSearchAlert")
    public void delete(@PathVariable UUID id) {
        alerts.delete(user(), id);
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
