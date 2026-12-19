package sn.parkimarket.rental.application;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SeoService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.phone.PhoneNumber;
import sn.parkimarket.listing.application.PublicListingService;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.parking.application.ParkingAccess;
import sn.parkimarket.rental.domain.PaymentMode;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.ReservationRepository;
import sn.parkimarket.user.application.NewAccount;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/**
 * F-PRO-35, F-CLI-43, F-PRO-36 : réservation au guichet et QR code.
 *
 * <ul>
 *   <li>L'établissement saisit le téléphone du client, rien d'autre n'est obligatoire. Sans compte, un compte minimal
 *       est créé (mot de passe inconnu de tous) et le client reçoit un SMS avec sa réservation et un lien pour activer
 *       son compte : aucun code à taper au guichet.
 *   <li>La commission s'applique comme pour toute réservation (paiement direct, due par l'établissement).
 *   <li>Le QR code porte un jeton opaque, jamais l'identifiant ; seul le personnel de l'établissement de la
 *       réservation le lit, et il ouvre la remise du véhicule.
 * </ul>
 */
@Service
@RequiredArgsConstructor
@Transactional
public class CounterReservationService {

    public static final String PHONE_INVALID = "COUNTER_PHONE_INVALID";
    private static final String QR_PREFIX = "PKM-";
    private static final SecureRandom RANDOM = new SecureRandom();

    /** Ce que l'établissement saisit : le véhicule, la période et le téléphone du client. */
    public record Request(
            UUID listingId,
            LocalDateTime start,
            LocalDateTime end,
            String phone,
            String clientName,
            boolean withChauffeur,
            List<Integer> optionPositions) {}

    /** Réservation créée, et si le compte du client vient d'être créé. */
    public record Created(Reservation reservation, boolean newAccount) {}

    /** Ce que le scan permet de faire ensuite. */
    public record Scanned(Reservation reservation, String clientName) {}

    private final ReservationService reservations;
    private final ReservationRepository repository;
    private final PublicListingService listings;
    private final ParkingAccess parkings;
    private final UserService users;
    private final PasswordEncoder passwordEncoder;
    private final NotificationService notifications;
    private final SeoService seo;
    private final MessageSource texts;

    public Created create(UUID staffId, Request request) {
        UUID parkingId = listings.byId(request.listingId()).view().listing().getParkingId();
        parkings.require(staffId, parkingId, true);
        String phone = PhoneNumber.parse(request.phone())
                .map(PhoneNumber::e164)
                .orElseThrow(() -> new ApiException(
                        HttpStatus.BAD_REQUEST, PHONE_INVALID, "Indiquez le téléphone du client avec son indicatif."));
        var existing = users.findByPhone(phone);
        User client = existing.orElseGet(() -> users.create(minimalAccount(phone, request.clientName())));
        Reservation reservation = reservations.createAtCounter(
                new ReservationService.NewReservation(
                        client.getId(),
                        request.listingId(),
                        request.start(),
                        request.end(),
                        request.withChauffeur(),
                        request.optionPositions() == null ? List.of() : request.optionPositions(),
                        PaymentMode.ESPECES),
                staffId);
        notifyClient(client, reservation, phone, existing.isEmpty());
        return new Created(reservation, existing.isEmpty());
    }

    private NewAccount minimalAccount(String phone, String name) {
        String clean = name == null ? "" : name.strip();
        int space = clean.indexOf(' ');
        String first = clean.isEmpty() ? "Client" : space < 0 ? clean : clean.substring(0, space);
        String last = clean.isEmpty() || space < 0
                ? "ParkiMarket"
                : clean.substring(space + 1).strip();
        // Personne ne connaît ce mot de passe : le client choisit le sien avec le lien d'activation.
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(24));
        return new NewAccount(first, last, phone, null, passwordEncoder.encode(secret), false, false);
    }

    private void notifyClient(User client, Reservation reservation, String phone, boolean newAccount) {
        String site = seo.config().siteUrl();
        String link = newAccount
                ? site + "/mot-de-passe-oublie?telephone=" + java.net.URLEncoder.encode(phone, StandardCharsets.UTF_8)
                : site + "/mes-reservations/" + reservation.getId();
        String key = newAccount ? "counter.created_new" : "counter.created";
        var locale = java.util.Locale.FRENCH;
        notifications.send(new Notice(
                client.getId(),
                "COUNTER_RESERVATION",
                texts.getMessage(key + ".title", null, locale),
                texts.getMessage(key + ".detail", new Object[] {reservation.getReference()}, locale),
                "/mes-reservations/" + reservation.getId(),
                null,
                phone,
                texts.getMessage(key + ".body", new Object[] {reservation.getReference(), link}, locale)));
    }

    // ----- QR code -----

    /** F-CLI-43 : le contenu du QR code du client, créé à la première demande. */
    public String qrContent(UUID clientId, UUID reservationId) {
        Reservation reservation = repository
                .lockById(reservationId)
                .filter(found -> found.getClientId().equals(clientId))
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable."));
        if (reservation.getQrToken() == null) {
            reservation.issueQrToken(Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes(24)));
        }
        return QR_PREFIX + reservation.getQrToken();
    }

    /**
     * F-PRO-36 : le personnel d'un établissement scanne. Un code inconnu ou d'un autre établissement donne la même
     * réponse : « introuvable ».
     */
    @Transactional(readOnly = true)
    public Scanned scan(UUID staffId, UUID parkingId, String code) {
        parkings.require(staffId, parkingId, false);
        String token = code == null ? "" : code.strip();
        if (token.startsWith(QR_PREFIX)) {
            token = token.substring(QR_PREFIX.length());
        }
        Reservation reservation = token.isEmpty()
                ? null
                : repository
                        .findByQrToken(token)
                        .filter(found -> found.getParkingId().equals(parkingId))
                        .orElse(null);
        if (reservation == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
        }
        String name = users.findById(reservation.getClientId())
                .map(user -> (user.getFirstName() + " " + user.getLastName()).trim())
                .orElse("");
        return new Scanned(reservation, name);
    }

    private static byte[] randomBytes(int size) {
        byte[] bytes = new byte[size];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
