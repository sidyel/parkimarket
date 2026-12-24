package sn.parkimarket.alert.application;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.alert.domain.AlertCriteria;
import sn.parkimarket.alert.domain.SearchAlert;
import sn.parkimarket.alert.infrastructure.SearchAlertRepository;
import sn.parkimarket.auth.application.ContactChannels;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.text.Slugs;
import sn.parkimarket.common.time.BusinessTime;
import sn.parkimarket.listing.application.SearchCriteria;
import sn.parkimarket.listing.application.SearchService;
import sn.parkimarket.listing.domain.ListingType;
import sn.parkimarket.listing.infrastructure.ListingSearchRepository.Match;
import sn.parkimarket.notification.application.Notice;
import sn.parkimarket.notification.application.NotificationService;
import sn.parkimarket.user.application.UserService;
import sn.parkimarket.user.domain.User;

/**
 * F-CLI-17 : alertes de recherche. Un client en a au plus 10 (réglage). Chaque jour, après l'heure réglée, il reçoit
 * UN SEUL message groupé qui rassemble les nouvelles annonces de toutes ses alertes : dans l'application, et par
 * e-mail seulement si l'adresse est prouvée (et selon ses préférences). Jamais de SMS. Chaque alerte a un lien pour
 * l'arrêter sans connexion.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SearchAlertService {

    public static final String LIMIT = "ALERT_LIMIT";

    private static final int LOOKUP = 100;

    private final SearchAlertRepository alerts;
    private final SearchService search;
    private final UserService users;
    private final ContactChannels contacts;
    private final NotificationService notifications;
    private final MessageSource messages;
    private final SettingService settings;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    @Transactional
    public SearchAlert create(UUID userId, String name, AlertCriteria criteria) {
        if (alerts.count(userId) >= settings.getInt("alerts.max_per_client")) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    LIMIT,
                    "Vous avez déjà " + settings.getInt("alerts.max_per_client") + " alertes : supprimez-en une.");
        }
        if (criteria.priceMin() != null && criteria.priceMax() != null && criteria.priceMin() > criteria.priceMax()
                || criteria.yearMin() != null
                        && criteria.yearMax() != null
                        && criteria.yearMin() > criteria.yearMax()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_ERROR, "Intervalle invalide.");
        }
        byte[] bytes = new byte[24];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String clean = name == null || name.isBlank() ? null : name.strip();
        return alerts.insert(userId, clean, criteria, token, clock.instant());
    }

    @Transactional(readOnly = true)
    public List<SearchAlert> mine(UUID userId) {
        return alerts.of(userId);
    }

    @Transactional
    public void delete(UUID userId, UUID id) {
        if (!alerts.delete(userId, id)) {
            throw new ApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "Introuvable.");
        }
    }

    /** Le lien « arrêter cette alerte » : sans connexion, et sans dire si le jeton existait. */
    @Transactional
    public void stop(String token) {
        alerts.deleteByToken(token);
    }

    /**
     * Envoie, à chaque client qui a des alertes et n'a pas encore reçu son message du jour, un message groupé des
     * annonces publiées depuis sa dernière vérification. Sans nouvelle annonce, rien n'est envoyé (et la journée reste
     * libre). Ne fait rien avant l'heure réglée.
     *
     * @return le nombre de messages envoyés
     */
    @Transactional
    public int sendDue() {
        Instant now = clock.instant();
        ZonedDateTime local = now.atZone(BusinessTime.ZONE);
        if (local.getHour() < settings.getInt("alerts.send_hour")) {
            return 0;
        }
        LocalDate today = local.toLocalDate();
        int sent = 0;
        for (UUID userId : alerts.usersWithAlerts()) {
            if (alerts.lastSent(userId).filter(today::equals).isPresent()) {
                continue;
            }
            User user = users.findById(userId).filter(User::canSignIn).orElse(null);
            if (user == null) {
                continue;
            }
            if (tell(user, now)) {
                alerts.sent(userId, today);
                sent++;
            }
        }
        if (sent > 0) {
            log.info("{} message(s) d'alertes de recherche envoyé(s)", sent);
        }
        return sent;
    }

    private boolean tell(User user, Instant now) {
        Map<UUID, Match> found = new LinkedHashMap<>();
        List<SearchAlert> withNews = new ArrayList<>();
        for (SearchAlert alert : alerts.of(user.getId())) {
            List<Match> matches = search.publishedBetween(toSearch(alert.criteria()), alert.checkedAt(), now, LOOKUP);
            alerts.checked(alert.id(), now);
            if (!matches.isEmpty()) {
                withNews.add(alert);
                matches.forEach(match -> found.putIfAbsent(match.id(), match));
            }
        }
        if (found.isEmpty()) {
            return false;
        }
        String site = settings.getText("seo.site_url").orElse("");
        int listed = settings.getInt("alerts.max_listed");
        StringBuilder body = new StringBuilder(text("alert.new.intro", found.size()));
        found.values().stream()
                .limit(listed)
                .forEach(match -> body.append("\n- ")
                        .append(match.title())
                        .append(" : ")
                        .append(site)
                        .append("/vehicule/")
                        .append(Slugs.of(match.title()))
                        .append("-")
                        .append(match.shortCode()));
        if (found.size() > listed) {
            body.append("\n").append(text("alert.new.more"));
        }
        for (SearchAlert alert : withNews) {
            body.append("\n")
                    .append(text("alert.new.stop", label(alert), site + "/alertes/arreter/" + alert.stopToken()));
        }
        notifications.send(new Notice(
                user.getId(),
                "SEARCH_ALERT",
                text("alert.new.title"),
                body.toString(),
                "/mes-alertes",
                contacts.verifiedEmail(user).orElse(null),
                null,
                null));
        return true;
    }

    /** Le libellé d'une alerte : son nom, sinon un résumé de ses critères. */
    String label(SearchAlert alert) {
        if (alert.name() != null) {
            return alert.name();
        }
        AlertCriteria c = alert.criteria();
        StringBuilder label =
                new StringBuilder(text(c.type() == ListingType.VENTE ? "alert.label.sale" : "alert.label.rent"));
        if (c.city() != null && !c.city().isBlank()) {
            label.append(text("alert.label.in", pretty(c.city())));
        }
        if (c.category() != null && !c.category().isEmpty()) {
            label.append(", ")
                    .append(String.join(
                            ", ", c.category().stream().map(this::pretty).toList()));
        }
        return label.toString();
    }

    private String pretty(String slug) {
        String spaced = slug.replace('-', ' ').strip();
        return spaced.isEmpty() ? spaced : spaced.substring(0, 1).toUpperCase(Locale.FRENCH) + spaced.substring(1);
    }

    private String text(String key, Object... arguments) {
        return messages.getMessage(key, arguments.length == 0 ? null : arguments, Locale.FRENCH);
    }

    static SearchCriteria toSearch(AlertCriteria c) {
        return new SearchCriteria(
                c.type(),
                c.city(),
                c.district(),
                c.brand(),
                c.model(),
                c.category(),
                c.yearMin(),
                c.yearMax(),
                c.priceMin(),
                c.priceMax(),
                c.fuel(),
                c.gearbox(),
                c.seats(),
                Boolean.TRUE.equals(c.chauffeur()),
                Boolean.TRUE.equals(c.airConditioning()),
                c.q(),
                SearchCriteria.Sort.RECENT,
                1,
                null,
                null,
                null);
    }
}
