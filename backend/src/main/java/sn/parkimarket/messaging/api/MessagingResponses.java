package sn.parkimarket.messaging.api;

import io.swagger.v3.oas.annotations.media.Schema;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import sn.parkimarket.messaging.application.MessagingService;
import sn.parkimarket.messaging.domain.Side;

/** Réponses communes aux deux côtés de la messagerie (F-CLI-52). */
final class MessagingResponses {

    private MessagingResponses() {}

    @Schema(name = "MessageAttachment")
    record Attachment(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String name,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String contentType) {}

    @Schema(name = "MessageListingTag", description = "Annonce dont parle le message")
    record ListingTag(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            String title) {}

    @Schema(name = "MessageReservationTag", description = "Réservation dont parle le message")
    record ReservationTag(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            String reference) {}

    @Schema(name = "ChatMessage")
    record Message(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Side side,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED, description = "Écrit par la personne qui lit")
            boolean mine,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "Texte brut ; numéros et e-mails masqués tant que les coordonnées sont fermées")
            String body,

            Attachment attachment,
            ListingTag listing,
            ReservationTag reservation,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            boolean read,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Instant createdAt) {

        static Message of(MessagingService.MessageView view) {
            return new Message(
                    view.id(),
                    view.side(),
                    view.mine(),
                    view.body(),
                    view.attachment() == null
                            ? null
                            : new Attachment(
                                    view.attachment().name(), view.attachment().contentType()),
                    view.listing() == null
                            ? null
                            : new ListingTag(view.listing().id(), view.listing().title()),
                    view.reservation() == null
                            ? null
                            : new ReservationTag(
                                    view.reservation().id(), view.reservation().reference()),
                    view.read(),
                    view.createdAt());
        }
    }

    @Schema(name = "ConversationItem")
    record Conversation(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID parkingId,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description = "L'autre personne : établissement ou client")
            String title,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            String preview,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long unread,

            Instant lastMessageAt) {

        static Conversation of(MessagingService.ConversationView view) {
            return new Conversation(
                    view.id(), view.parkingId(), view.title(), view.preview(), view.unread(), view.lastMessageAt());
        }
    }

    @Schema(name = "ConversationList")
    record Inbox(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            long unread,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Conversation> items) {

        static Inbox of(MessagingService.ListView view) {
            return new Inbox(
                    view.unread(), view.items().stream().map(Conversation::of).toList());
        }
    }

    @Schema(name = "ConversationThread")
    record Thread(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            Conversation conversation,

            @Schema(
                    requiredMode = Schema.RequiredMode.REQUIRED,
                    description =
                            "Numéros et e-mails masqués : aucun essai confirmé, achat bloqué ni location confirmée")
            boolean contactsHidden,

            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            List<Message> messages,

            @Schema(description = "Lien wa.me vers l'établissement ; absent tant que les coordonnées sont masquées")
            String whatsappUrl) {

        static Thread of(MessagingService.ThreadView view) {
            return new Thread(
                    Conversation.of(view.conversation()),
                    view.contactsHidden(),
                    view.messages().stream().map(Message::of).toList(),
                    view.whatsappUrl());
        }
    }

    @Schema(name = "OpenedConversation")
    record Opened(
            @Schema(requiredMode = Schema.RequiredMode.REQUIRED)
            UUID id) {}
}
