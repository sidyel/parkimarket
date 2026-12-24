package sn.parkimarket.alert.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.alert.application.SearchAlertService;

/** F-CLI-17 : le lien « arrêter cette alerte » des messages, sans connexion. */
@RestController
@RequestMapping("/api/v1/public/search-alerts")
@RequiredArgsConstructor
@Tag(name = "PublicSearchAlerts")
public class PublicSearchAlertController {

    private final SearchAlertService alerts;

    /** Toujours 204 : le lien ne dit pas si l'alerte existait encore. */
    @PostMapping("/{token}/stop")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(operationId = "stopSearchAlert")
    public void stop(@PathVariable String token) {
        alerts.stop(token);
    }
}
