package sn.parkimarket.parking.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.MessageSource;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.AuditService;
import sn.parkimarket.admin.application.SeoService;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.phone.PhoneNumber;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.parking.domain.Parking;
import sn.parkimarket.parking.domain.ParkingManager;
import sn.parkimarket.parking.domain.ParkingManager.State;
import sn.parkimarket.parking.infrastructure.ParkingManagerRepository;
import sn.parkimarket.parking.infrastructure.ParkingRepository;
import sn.parkimarket.user.application.PhoneProven;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/** F-PRO-04 : inviter un gestionnaire par téléphone, le rattacher à un ou plusieurs établissements, le désactiver. */
@Service
@RequiredArgsConstructor
@Transactional
public class ManagerService {

    public static final String PHONE_NOT_SUPPORTED = "MANAGER_PHONE_NOT_SUPPORTED";
    public static final String SELF = "MANAGER_SELF";
    public static final String INVITATION_LIMIT = "MANAGER_INVITATION_LIMIT";

    private final ParkingManagerRepository managers;
    private final ParkingRepository parkings;
    private final ParkingAccess access;
    private final UserService users;
    private final ContactChannels contacts;
    private final SettingService settings;
    private final SeoService seo;
    private final NotificationService notifications;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final MessageSource messages;
    private final Clock clock;

    /** @param name prénom et nom, une fois la personne rattachée */
    public record View(UUID id, String phone, String name, State status) {}

    @Transactional(readOnly = true)
    public List<View> list(UUID ownerId, UUID parkingId) {
        access.requireOwner(ownerId, parkingId, false);
        return views(parkingId);
    }

    public List<View> invite(UUID ownerId, UUID parkingId, String input, List<UUID> otherParkingIds, String ip) {
        Set<UUID> targets = new LinkedHashSet<>();
        targets.add(parkingId);
        if (otherParkingIds != null) {
            targets.addAll(otherParkingIds);
        }
        targets.forEach(id -> access.requireOwner(ownerId, id, true));
        String phone = reachable(input);
        if (users.findById(ownerId).orElseThrow().getPhone().equals(phone)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, SELF, "Vous gérez déjà vos établissements.");
        }

        managers.lockKey("manager-invitations:" + ownerId);
        Instant now = clock.instant();
        Instant expiresAt = now.plus(Duration.ofDays(settings.getInt("managers.invitation_days")));
        List<ParkingManager> invited = new ArrayList<>();
        for (UUID target : targets) {
            ParkingManager row = managers.findByParkingIdAndPhone(target, phone).orElse(null);
            if (row == null) {
                invited.add(managers.save(new ParkingManager(target, phone, expiresAt)));
            } else if (row.state(now) == State.DESACTIVE) {
                row.invite(expiresAt);
                invited.add(row);
            }
        }
        if (invited.isEmpty()) {
            return views(parkingId);
        }
        if (managers.countSends(ownerId, now.minus(Duration.ofDays(1)))
                >= settings.getInt("managers.max_invitations_per_day")) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, INVITATION_LIMIT, "Trop d'invitations aujourd'hui.");
        }
        managers.recordSend(ownerId, now);

        String names = String.join(
                ", ",
                invited.stream()
                        .map(row -> parkings.findById(row.getParkingId())
                                .map(Parking::getName)
                                .orElseThrow())
                        .toList());
        User existing = users.findByPhone(phone).orElse(null);
        if (existing != null && existing.isPhoneVerified() && existing.canSignIn()) {
            // Une personne qui a déjà un compte choisit : elle n'est rattachée qu'après avoir accepté.
            notifications.send(new Notice(
                    existing.getId(),
                    "MANAGER_INVITATION",
                    text("manager.invitation.title"),
                    text("manager.invitation.detail", names),
                    "/mes-notifications",
                    null,
                    contacts.smsNumber(existing).orElse(null),
                    text("manager.invitation.body", names, seo.config().siteUrl() + "/mes-notifications")));
        } else {
            events.publishEvent(new ManagerInvited(phone, names));
        }
        invited.forEach(row -> audit.record(
                "MANAGER_INVITED",
                "PARKING",
                row.getParkingId(),
                null,
                Map.of("managerId", row.getId().toString()),
                ip));
        return views(parkingId);
    }

    /** Une invitation à laquelle la personne connectée peut répondre. */
    public record Pending(UUID id, String establishment) {}

    @Transactional(readOnly = true)
    public List<Pending> invitationsFor(UUID userId) {
        return answerable(userId).stream()
                .map(row -> new Pending(
                        row.getId(),
                        parkings.findById(row.getParkingId()).orElseThrow().getName()))
                .toList();
    }

    public void accept(UUID userId, UUID id, String ip) {
        ParkingManager row = mine(userId, id);
        row.attach(userId, clock.instant());
        users.grantManager(userId);
        answered("MANAGER_ACCEPTED", row, ip);
    }

    public void refuse(UUID userId, UUID id, String ip) {
        ParkingManager row = mine(userId, id);
        row.deactivate();
        answered("MANAGER_REFUSED", row, ip);
    }

    private void answered(String action, ParkingManager row, String ip) {
        audit.record(
                action,
                "PARKING",
                row.getParkingId(),
                null,
                Map.of("managerId", row.getId().toString()),
                ip);
    }

    /** L'invitation d'une autre personne, expirée ou déjà traitée, n'existe pas pour celle-ci (SEC-03). */
    private ParkingManager mine(UUID userId, UUID id) {
        return answerable(userId).stream()
                .filter(row -> row.getId().equals(id))
                .findFirst()
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
    }

    private List<ParkingManager> answerable(UUID userId) {
        User user = users.findById(userId).orElse(null);
        if (user == null || user.getPhone() == null || !user.isPhoneVerified() || !user.canSignIn()) {
            return List.of();
        }
        Instant now = clock.instant();
        return managers.findByPhoneAndUserIdIsNullAndActiveTrue(user.getPhone()).stream()
                .filter(row -> row.state(now) == State.INVITE)
                .filter(row -> access.open(row.getParkingId()))
                .toList();
    }

    /** @param everywhere sur tous les établissements de ce propriétaire, et pas seulement celui-ci */
    public void deactivate(UUID ownerId, UUID parkingId, UUID id, boolean everywhere, String ip) {
        access.requireOwner(ownerId, parkingId, false);
        ParkingManager found = managers.findByIdAndParkingId(id, parkingId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        List<ParkingManager> rows =
                everywhere ? managers.findByPhoneAndOwner(found.getPhone(), ownerId) : List.of(found);
        for (ParkingManager row : rows) {
            if (row.isActive()) {
                row.deactivate();
                audit.record(
                        "MANAGER_REMOVED",
                        "PARKING",
                        row.getParkingId(),
                        null,
                        Map.of("managerId", row.getId().toString()),
                        ip);
            }
        }
        managers.flush();
        rows.stream()
                .map(ParkingManager::getUserId)
                .filter(Objects::nonNull)
                .distinct()
                .filter(user -> !managers.existsByUserIdAndActiveTrue(user))
                .forEach(users::revokeManager);
    }

    /** L'invitation s'applique à la création du compte, dans la même transaction, si le numéro est prouvé. */
    @EventListener
    public void on(PhoneProven event) {
        Instant now = clock.instant();
        List<ParkingManager> pending = managers.findByPhoneAndUserIdIsNullAndActiveTrue(event.phone()).stream()
                .filter(row -> row.state(now) == State.INVITE)
                .toList();
        pending.forEach(row -> row.attach(event.userId(), now));
        if (!pending.isEmpty()) {
            users.grantManager(event.userId());
        }
    }

    private List<View> views(UUID parkingId) {
        Instant now = clock.instant();
        List<ParkingManager> rows = managers.findByParkingIdAndActiveTrueOrderByCreatedAt(parkingId).stream()
                .filter(row -> row.state(now) != State.DESACTIVE)
                .toList();
        Map<UUID, String> names = users.displayNames(rows.stream()
                .map(ParkingManager::getUserId)
                .filter(Objects::nonNull)
                .toList());
        return rows.stream()
                .map(row -> new View(
                        row.getId(),
                        row.getPhone(),
                        row.getUserId() == null ? null : names.get(row.getUserId()),
                        row.state(now)))
                .toList();
    }

    /** L'invitation ne peut s'attacher qu'à un numéro prouvé par SMS : le pays doit être couvert. */
    private String reachable(String input) {
        return PhoneNumber.parse(input)
                .filter(number ->
                        settings.getStringList("sms.allowed_countries").contains(number.region()))
                .map(PhoneNumber::e164)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, PHONE_NOT_SUPPORTED, "Ce numéro ne peut pas recevoir d'invitation."));
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }
}
