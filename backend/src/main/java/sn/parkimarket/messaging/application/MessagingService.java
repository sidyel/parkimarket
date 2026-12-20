package sn.parkimarket.messaging.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.image.DocumentSanitizer;
import sn.parkimarket.common.image.ImageSanitizer;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.messaging.domain.Conversation;
import sn.parkimarket.messaging.domain.Message;
import sn.parkimarket.messaging.domain.Side;
import sn.parkimarket.messaging.infrastructure.ConversationRepository;
import sn.parkimarket.messaging.infrastructure.MessageRepository;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.rental.application.ReservationService;
import sn.parkimarket.user.application.UserService;

/**
 * F-CLI-52, F-CLI-30 : une conversation par client et par établissement. Le client y entre par son compte, l'équipe
 * (propriétaire et gestionnaires actifs) par les droits sur l'établissement (SEC-03). Les textes sont nettoyés (SEC-09),
 * les pièces jointes sont contrôlées et privées (SEC-06), les coordonnées sont masquées à l'affichage (option C).
 */
@Service
@RequiredArgsConstructor
@Transactional
public class MessagingService {

    public static final String RATE_LIMIT = "MESSAGE_RATE_LIMIT";
    public static final String OWN_ESTABLISHMENT = "MESSAGE_OWN_ESTABLISHMENT";

    private final ConversationRepository conversations;
    private final MessageRepository messages;
    private final ParkingAccess parkings;
    private final UserService users;
    private final ContactChannels contacts;
    private final NotificationService notifications;
    private final SettingService settings;
    private final AuditService audit;
    private final FileStorage storage;
    private final DocumentSanitizer documentSanitizer;
    private final PublicListingService listings;
    private final ReservationService reservations;
    private final List<ContactUnlockSource> unlocks;
    private final MessageSource texts;
    private final Clock clock;

    public record ListingTag(UUID id, String title) {}

    public record ReservationTag(UUID id, String reference) {}

    public record AttachmentView(String name, String contentType) {}

    public record MessageView(
            UUID id,
            Side side,
            boolean mine,
            String body,
            AttachmentView attachment,
            ListingTag listing,
            ReservationTag reservation,
            boolean read,
            Instant createdAt) {}

    public record ConversationView(
            UUID id, UUID parkingId, String title, String preview, long unread, Instant lastMessageAt) {}

    public record ThreadView(
            ConversationView conversation, boolean contactsHidden, List<MessageView> messages, String whatsappUrl) {}

    public record ListView(long unread, List<ConversationView> items) {}

    public record AttachmentFile(String name, String contentType, byte[] content) {}

    /** Pièce jointe reçue, avant contrôle. */
    public record Upload(byte[] content) {}

    /** Ce que dit un message : un texte, une pièce, et l'annonce ou la réservation dont il parle. */
    public record Draft(String text, Upload file, UUID listingId, UUID reservationId) {}

    // ----- côté client -----

    /** « Contacter » depuis une annonce ou une réservation : ouvre la conversation existante, ou la crée. */
    public UUID openAsClient(UUID clientId, UUID listingId, UUID reservationId) {
        UUID parkingId;
        if (reservationId != null) {
            var reservation = reservations.contextOf(reservationId);
            if (!reservation.clientId().equals(clientId)) {
                throw notFound();
            }
            parkingId = reservation.parkingId();
        } else if (listingId != null) {
            parkingId = listings.visibleContext(listingId).parkingId();
        } else {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Indiquez l'annonce ou la réservation.");
        }
        if (parkings.staffOf(parkingId).contains(clientId)) {
            throw new ApiException(
                    HttpStatus.CONFLICT, OWN_ESTABLISHMENT, "Vous ne pouvez pas écrire à votre propre établissement.");
        }
        return conversation(parkingId, clientId).getId();
    }

    @Transactional(readOnly = true)
    public ListView listForClient(UUID clientId) {
        return list(
                conversations.findByClientIdAndLastMessageAtIsNotNullOrderByLastMessageAtDesc(clientId), Side.CLIENT);
    }

    public ThreadView threadForClient(UUID clientId, UUID id) {
        Conversation conversation = ofClient(clientId, id);
        markRead(conversation, Side.CLIENT);
        return thread(conversation, Side.CLIENT);
    }

    public ThreadView sendAsClient(UUID clientId, UUID id, Draft draft) {
        Conversation conversation = ofClient(clientId, id);
        send(conversation, Side.CLIENT, clientId, draft);
        return thread(conversation, Side.CLIENT);
    }

    @Transactional(readOnly = true)
    public AttachmentFile attachmentForClient(UUID clientId, UUID id, UUID messageId) {
        return attachment(ofClient(clientId, id), messageId);
    }

    // ----- côté administrateur -----

    /**
     * F-ADM-41 : l'administrateur lit la conversation du client avec l'établissement d'une réservation en litige, sans
     * masquage des coordonnées (il doit voir ce qui s'est dit). Chaque lecture est inscrite au journal d'audit.
     */
    public java.util.Optional<ThreadView> threadForAdmin(UUID reservationId, String ip) {
        var reservation = reservations.contextOf(reservationId);
        var conversation = conversations.findByParkingIdAndClientId(reservation.parkingId(), reservation.clientId());
        audit.record(
                "ADMIN_CONVERSATION_READ",
                "RESERVATION",
                reservationId,
                java.util.Map.of(),
                java.util.Map.of(
                        "conversationId",
                        conversation.map(c -> c.getId().toString()).orElse("aucune")),
                ip);
        return conversation.map(found -> thread(found, Side.STAFF, true));
    }

    // ----- côté établissement -----

    /** « Écrire au client » depuis une réservation de l'établissement. */
    public UUID openAsStaff(UUID userId, UUID parkingId, UUID reservationId) {
        parkings.require(userId, parkingId, true);
        var reservation = reservations.contextOf(reservationId);
        if (!reservation.parkingId().equals(parkingId)) {
            throw notFound();
        }
        return conversation(parkingId, reservation.clientId()).getId();
    }

    @Transactional(readOnly = true)
    public ListView listForStaff(UUID userId, UUID parkingId) {
        parkings.require(userId, parkingId, false);
        return list(
                conversations.findByParkingIdAndLastMessageAtIsNotNullOrderByLastMessageAtDesc(parkingId), Side.STAFF);
    }

    public ThreadView threadForStaff(UUID userId, UUID parkingId, UUID id) {
        Conversation conversation = ofStaff(userId, parkingId, id, false);
        markRead(conversation, Side.STAFF);
        return thread(conversation, Side.STAFF);
    }

    public ThreadView sendAsStaff(UUID userId, UUID parkingId, UUID id, Draft draft) {
        Conversation conversation = ofStaff(userId, parkingId, id, true);
        send(conversation, Side.STAFF, userId, draft);
        return thread(conversation, Side.STAFF);
    }

    @Transactional(readOnly = true)
    public AttachmentFile attachmentForStaff(UUID userId, UUID parkingId, UUID id, UUID messageId) {
        return attachment(ofStaff(userId, parkingId, id, false), messageId);
    }

    // ----- envoi -----

    private void send(Conversation conversation, Side side, UUID senderId, Draft draft) {
        String text = clean(draft.text());
        if (text.length() > settings.getInt("messaging.max_length")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Ce message est trop long.");
        }
        if (text.isEmpty() && draft.file() == null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Écrivez un message ou joignez un fichier.");
        }
        Instant now = clock.instant();
        if (messages.countBySenderIdAndCreatedAtAfter(senderId, now.minus(Duration.ofMinutes(1)))
                >= settings.getInt("messaging.max_per_minute")) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS, RATE_LIMIT, "Trop de messages envoyés. Patientez une minute.");
        }
        UUID listingId = listingContext(conversation, draft.listingId());
        UUID reservationId = reservationContext(conversation, draft.reservationId());
        String attachmentId = null;
        String attachmentType = null;
        String attachmentName = null;
        if (draft.file() != null) {
            if (draft.file().content().length > settings.getInt("messaging.attachment_max_bytes")) {
                throw new ApiException(
                        HttpStatus.CONTENT_TOO_LARGE, ErrorCode.FILE_TOO_LARGE, "Ce fichier est trop volumineux.");
            }
            DocumentSanitizer.Checked checked = documentSanitizer.check(
                    draft.file().content(),
                    new ImageSanitizer.Limits(
                            settings.getInt("messaging.attachment_max_bytes"),
                            settings.getInt("files.photo.max_pixels"),
                            settings.getInt("files.document.max_side")));
            attachmentId = storage.upload(
                    Folders.messages(conversation.getId()), checked.content(), checked.type(), Visibility.PRIVATE);
            String stored = attachmentId;
            Uploads.afterRollback(() -> storage.delete(stored, checked.type(), Visibility.PRIVATE));
            attachmentType = checked.type().getContentType();
            attachmentName = "piece-jointe." + checked.type().getExtension();
        }
        boolean firstOfSeries =
                messages.countByConversationIdAndSenderSideAndReadAtIsNull(conversation.getId(), side) == 0;
        messages.save(new Message(
                conversation.getId(),
                senderId,
                side,
                text,
                listingId,
                reservationId,
                attachmentId,
                attachmentName,
                attachmentType));
        conversation.messageSent(now);
        // Répondre vaut lecture de ce qui attendait.
        markRead(conversation, side);
        if (firstOfSeries) {
            announce(conversation, side);
        }
    }

    /** 13.2 : une alerte dans l'application au premier message non lu d'une série ; le SMS vient plus tard. */
    private void announce(Conversation conversation, Side from) {
        if (from == Side.CLIENT) {
            String who = users.displayNames(List.of(conversation.getClientId())).get(conversation.getClientId());
            parkings.staffOf(conversation.getParkingId())
                    .forEach(person -> notice(person, who, "/espace/messages/" + conversation.getId()));
        } else {
            notice(
                    conversation.getClientId(),
                    parkings.info(conversation.getParkingId()).name(),
                    "/mes-messages/" + conversation.getId());
        }
    }

    private void notice(UUID userId, String from, String link) {
        notifications.send(new Notice(
                userId,
                "NEW_MESSAGE",
                text("message.new.title"),
                text("message.new.detail", from),
                link,
                null,
                null,
                text("message.sms")));
    }

    /** 13.2 : SMS pour les séries restées non lues après le délai réglé, une seule fois par série. */
    public int sendDueSms() {
        Instant now = clock.instant();
        Instant before = now.minus(Duration.ofMinutes(settings.getInt("messaging.sms_delay_minutes")));
        int sent = 0;
        for (Side from : Side.values()) {
            for (Conversation conversation : conversations.awaitingSms(from, before)) {
                List<UUID> recipients = from == Side.STAFF
                        ? List.of(conversation.getClientId())
                        : parkings.staffOf(conversation.getParkingId());
                for (UUID recipient : recipients) {
                    users.findById(recipient)
                            .flatMap(contacts::smsNumber)
                            .ifPresent(phone -> notifications.sendSmsOnly(recipient, phone, text("message.sms")));
                }
                conversation.smsSent(from.other(), now);
                sent++;
            }
        }
        return sent;
    }

    // ----- lecture -----

    private ListView list(List<Conversation> found, Side viewer) {
        Map<UUID, String> clientNames = viewer == Side.STAFF
                ? users.displayNames(
                        found.stream().map(Conversation::getClientId).distinct().toList())
                : Map.of();
        List<ConversationView> items = new ArrayList<>();
        long total = 0;
        for (Conversation conversation : found) {
            ConversationView view = view(conversation, viewer, clientNames);
            total += view.unread();
            items.add(view);
        }
        return new ListView(total, items);
    }

    private ConversationView view(Conversation conversation, Side viewer, Map<UUID, String> clientNames) {
        String title = viewer == Side.CLIENT
                ? parkings.info(conversation.getParkingId()).name()
                : clientNames.get(conversation.getClientId());
        long unread = messages.countByConversationIdAndSenderSideAndReadAtIsNull(conversation.getId(), viewer.other());
        boolean unlocked = unlocked(conversation);
        String preview = messages.findTop1ByConversationIdOrderByCreatedAtDesc(conversation.getId()).stream()
                .findFirst()
                .map(last -> last.getBody().isEmpty() ? "" : shown(last.getBody(), unlocked))
                .orElse("");
        return new ConversationView(
                conversation.getId(),
                conversation.getParkingId(),
                title,
                preview.length() > 120 ? preview.substring(0, 120) : preview,
                unread,
                conversation.getLastMessageAt());
    }

    private ThreadView thread(Conversation conversation, Side viewer) {
        return thread(conversation, viewer, false);
    }

    private ThreadView thread(Conversation conversation, Side viewer, boolean unmasked) {
        boolean unlocked = unmasked || unlocked(conversation);
        List<Message> all = messages.findByConversationIdOrderByCreatedAt(conversation.getId());
        Map<UUID, String> listingTitles = listings.titles(all.stream()
                .map(Message::getListingId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet()));
        Map<UUID, String> references = reservations.references(all.stream()
                .map(Message::getReservationId)
                .filter(java.util.Objects::nonNull)
                .collect(java.util.stream.Collectors.toSet()));
        List<MessageView> views = all.stream()
                .map(message -> new MessageView(
                        message.getId(),
                        message.getSenderSide(),
                        message.getSenderSide() == viewer,
                        shown(message.getBody(), unlocked),
                        message.hasAttachment()
                                ? new AttachmentView(message.getAttachmentName(), message.getAttachmentType())
                                : null,
                        message.getListingId() == null
                                ? null
                                : new ListingTag(message.getListingId(), listingTitles.get(message.getListingId())),
                        message.getReservationId() == null
                                ? null
                                : new ReservationTag(
                                        message.getReservationId(), references.get(message.getReservationId())),
                        message.getReadAt() != null,
                        message.getCreatedAt()))
                .toList();
        Map<UUID, String> names =
                viewer == Side.STAFF ? users.displayNames(List.of(conversation.getClientId())) : Map.of();
        return new ThreadView(
                view(conversation, viewer, names),
                !unlocked,
                views,
                viewer == Side.CLIENT && unlocked ? whatsapp(conversation, all, listingTitles) : null);
    }

    /**
     * MKT-14, option C : le lien {@code wa.me} vers le numéro professionnel n'est donné qu'une fois les coordonnées
     * débloquées (essai confirmé, achat bloqué ou location confirmée), avec la référence de l'annonce dans le message.
     */
    private String whatsapp(Conversation conversation, List<Message> all, Map<UUID, String> titles) {
        String digits = parkings.phoneOf(conversation.getParkingId()).replaceAll("\\D", "");
        if (digits.isEmpty()) {
            return null;
        }
        UUID listingId = all.stream()
                .map(Message::getListingId)
                .filter(java.util.Objects::nonNull)
                .reduce((first, second) -> second)
                .orElse(null);
        String message = listingId == null
                ? text("messaging.whatsapp.generic")
                : text("messaging.whatsapp.listing", titles.get(listingId), listings.pathOf(listingId));
        return "https://wa.me/" + digits + "?text="
                + java.net.URLEncoder.encode(message, java.nio.charset.StandardCharsets.UTF_8);
    }

    private AttachmentFile attachment(Conversation conversation, UUID messageId) {
        Message message = messages.findById(messageId)
                .filter(found -> found.getConversationId().equals(conversation.getId()) && found.hasAttachment())
                .orElseThrow(MessagingService::notFound);
        FileType type = FileType.ofContentType(message.getAttachmentType());
        byte[] content = storage.download(
                message.getAttachmentId(), type, Duration.ofSeconds(settings.getInt("files.document.link_seconds")));
        return new AttachmentFile(message.getAttachmentName(), type.getContentType(), content);
    }

    /** F-CLI-53 : une personne ne signale que les messages d'une conversation à laquelle elle participe. */
    @Transactional(readOnly = true)
    public boolean takesPart(UUID userId, UUID messageId) {
        return messages.findById(messageId)
                .flatMap(message -> conversations.findById(message.getConversationId()))
                .filter(conversation -> conversation.getClientId().equals(userId)
                        || parkings.staffOf(conversation.getParkingId()).contains(userId))
                .isPresent();
    }

    /** F-ADM-22 : l'auteur d'un message signalé. */
    @Transactional(readOnly = true)
    public java.util.Optional<UUID> senderOf(UUID messageId) {
        return messages.findById(messageId).map(Message::getSenderId);
    }

    // ----- règles -----

    private void markRead(Conversation conversation, Side viewer) {
        messages.readFrom(conversation.getId(), viewer.other(), clock.instant());
        conversation.read(viewer);
    }

    private boolean unlocked(Conversation conversation) {
        return unlocks.stream()
                .anyMatch(source -> source.unlocked(conversation.getClientId(), conversation.getParkingId()));
    }

    private static String shown(String body, boolean unlocked) {
        return unlocked ? body : ContactMasking.mask(body);
    }

    private UUID listingContext(Conversation conversation, UUID listingId) {
        if (listingId == null) {
            return null;
        }
        if (!listings.context(listingId).parkingId().equals(conversation.getParkingId())) {
            throw notFound();
        }
        return listingId;
    }

    private UUID reservationContext(Conversation conversation, UUID reservationId) {
        if (reservationId == null) {
            return null;
        }
        var reservation = reservations.contextOf(reservationId);
        if (!reservation.parkingId().equals(conversation.getParkingId())
                || !reservation.clientId().equals(conversation.getClientId())) {
            throw notFound();
        }
        return reservationId;
    }

    private Conversation conversation(UUID parkingId, UUID clientId) {
        return conversations
                .findByParkingIdAndClientId(parkingId, clientId)
                .orElseGet(() -> conversations.save(new Conversation(parkingId, clientId)));
    }

    private Conversation ofClient(UUID clientId, UUID id) {
        return conversations
                .findById(id)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(MessagingService::notFound);
    }

    private Conversation ofStaff(UUID userId, UUID parkingId, UUID id, boolean write) {
        parkings.require(userId, parkingId, write);
        return conversations
                .findById(id)
                .filter(found -> found.getParkingId().equals(parkingId))
                .orElseThrow(MessagingService::notFound);
    }

    /** SEC-09 : texte brut. Les balises, les caractères de commande et les espaces en trop sont retirés. */
    static String clean(String input) {
        if (input == null) {
            return "";
        }
        return input.replaceAll("<[^>]*>", "")
                .replace("<", "")
                .replace(">", "")
                .replaceAll("[\\p{Cntrl}&&[^\\n]]", "")
                .replaceAll("\\n{3,}", "\n\n")
                .strip();
    }

    private String text(String key, Object... arguments) {
        return texts.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }

    private static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
    }
}
