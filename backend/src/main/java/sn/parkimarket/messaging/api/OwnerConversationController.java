package sn.parkimarket.messaging.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import sn.parkimarket.common.security.CurrentUser;
import sn.parkimarket.messaging.application.MessagingService;

/** F-CLI-52 : la messagerie de l'établissement, pour son propriétaire et ses gestionnaires actifs (matrice 2.1, SEC-03). */
@RestController
@RequestMapping("/api/v1/owner/parkings/{parkingId}/conversations")
@PreAuthorize("hasAnyRole('OWNER', 'MANAGER')")
@RequiredArgsConstructor
@Tag(name = "OwnerConversations")
public class OwnerConversationController {

    private final MessagingService messaging;

    @Schema(name = "OpenClientConversation", description = "Une réservation de l'établissement : on écrit à son client")
    public record Open(
            @jakarta.validation.constraints.NotNull @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID reservationId) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listParkingConversations", summary = "Les conversations de l'établissement")
    public MessagingResponses.Inbox list(@PathVariable UUID parkingId) {
        return MessagingResponses.Inbox.of(messaging.listForStaff(user(), parkingId));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "openParkingConversation", summary = "Écrire au client d'une réservation")
    public MessagingResponses.Opened open(
            @PathVariable UUID parkingId, @jakarta.validation.Valid @RequestBody Open request) {
        return new MessagingResponses.Opened(messaging.openAsStaff(user(), parkingId, request.reservationId()));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getParkingConversation", summary = "Le fil ; ce qui attendait est marqué lu")
    public MessagingResponses.Thread get(@PathVariable UUID parkingId, @PathVariable UUID id) {
        return MessagingResponses.Thread.of(messaging.threadForStaff(user(), parkingId, id));
    }

    @PostMapping(
            value = "/{id}/messages",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "sendParkingMessage", summary = "Un texte ou une pièce jointe, au moins l'un des deux")
    public MessagingResponses.Thread send(
            @PathVariable UUID parkingId,
            @PathVariable UUID id,
            @RequestParam(required = false) String body,
            @RequestParam(required = false) UUID listingId,
            @RequestParam(required = false) UUID reservationId,
            @RequestParam(value = "file", required = false) MultipartFile file)
            throws IOException {
        return MessagingResponses.Thread.of(messaging.sendAsStaff(
                user(),
                parkingId,
                id,
                new MessagingService.Draft(body, Attachments.upload(file), listingId, reservationId)));
    }

    @GetMapping("/{id}/messages/{messageId}/attachment")
    @Operation(operationId = "downloadParkingMessageAttachment")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> attachment(
            @PathVariable UUID parkingId, @PathVariable UUID id, @PathVariable UUID messageId) {
        return Attachments.respond(messaging.attachmentForStaff(user(), parkingId, id, messageId));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
