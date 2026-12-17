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

/** F-CLI-52, F-CLI-30 : la messagerie du client avec les établissements. Il ne voit que ses conversations (SEC-03). */
@RestController
@RequestMapping("/api/v1/me/conversations")
@PreAuthorize("isAuthenticated()")
@RequiredArgsConstructor
@Tag(name = "MeConversations")
public class MeConversationController {

    private final MessagingService messaging;

    @Schema(
            name = "OpenConversation",
            description = "L'annonce ou la réservation dont on veut parler à l'établissement")
    public record Open(UUID listingId, UUID reservationId) {}

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "listMyConversations", summary = "Mes conversations, les plus récentes d'abord")
    public MessagingResponses.Inbox list() {
        return MessagingResponses.Inbox.of(messaging.listForClient(user()));
    }

    @PostMapping(consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "openMyConversation",
            summary = "« Contacter » : ouvre la conversation existante avec l'établissement, ou la crée")
    public MessagingResponses.Opened open(@RequestBody Open request) {
        return new MessagingResponses.Opened(
                messaging.openAsClient(user(), request.listingId(), request.reservationId()));
    }

    @GetMapping(value = "/{id}", produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "getMyConversation", summary = "Le fil ; ce qui attendait est marqué lu")
    public MessagingResponses.Thread get(@PathVariable UUID id) {
        return MessagingResponses.Thread.of(messaging.threadForClient(user(), id));
    }

    @PostMapping(
            value = "/{id}/messages",
            consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(operationId = "sendMyMessage", summary = "Un texte ou une pièce jointe, au moins l'un des deux")
    public MessagingResponses.Thread send(
            @PathVariable UUID id,
            @RequestParam(required = false) String body,
            @RequestParam(required = false) UUID listingId,
            @RequestParam(required = false) UUID reservationId,
            @RequestParam(value = "file", required = false) MultipartFile file)
            throws IOException {
        return MessagingResponses.Thread.of(messaging.sendAsClient(
                user(), id, new MessagingService.Draft(body, Attachments.upload(file), listingId, reservationId)));
    }

    @GetMapping("/{id}/messages/{messageId}/attachment")
    @Operation(operationId = "downloadMyMessageAttachment")
    @ApiResponse(
            responseCode = "200",
            content =
                    @Content(
                            mediaType = MediaType.APPLICATION_OCTET_STREAM_VALUE,
                            schema = @Schema(type = "string", format = "binary")))
    public ResponseEntity<byte[]> attachment(@PathVariable UUID id, @PathVariable UUID messageId) {
        return Attachments.respond(messaging.attachmentForClient(user(), id, messageId));
    }

    private static UUID user() {
        return CurrentUser.id().orElseThrow();
    }
}
