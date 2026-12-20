package sn.parkimarket.messaging.api;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import sn.parkimarket.messaging.application.MessagingService;

/** F-ADM-41 : l'administrateur lit la conversation liée à un litige. */
@RestController
@RequestMapping("/api/v1/admin/reservations/{id}/conversation")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
@Tag(name = "AdminConversations")
public class AdminConversationController {

    private final MessagingService messaging;

    @GetMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @Operation(
            operationId = "getReservationConversation",
            summary = "La conversation du client avec l'établissement (vide si aucun message)")
    public MessagingResponses.Thread get(@PathVariable UUID id, HttpServletRequest http) {
        return messaging
                .threadForAdmin(id, http.getRemoteAddr())
                .map(MessagingResponses.Thread::of)
                .orElse(null);
    }
}
