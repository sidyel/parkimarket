package sn.parkimarket.user.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.infrastructure.UserRepository;

/** F-CLI-04 : profil du compte connecté. */
@Service
@RequiredArgsConstructor
@Transactional
public class ProfileService {

    public static final String INVALID_BIRTH_DATE = "INVALID_BIRTH_DATE";
    public static final String UNSUPPORTED_LOCALE = "UNSUPPORTED_LOCALE";
    public static final String UNSUPPORTED_PHOTO = "UNSUPPORTED_PHOTO";
    static final String LOCALES = "profile.locales";
    static final String AVATARS = "avatars/";
    private static final Pattern AVATAR_NAME = Pattern.compile("[0-9a-f-]{36}\\.(?:jpg|png)");
    private static final ZoneId DAKAR = ZoneId.of("Africa/Dakar");
    private static final LocalDate OLDEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);

    private final UserRepository users;
    private final SettingService settings;
    private final PhotoProcessor photos;
    private final FileStorage storage;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ProfileOptions options() {
        return new ProfileOptions(locales(), settings.getInt(PhotoProcessor.MAX_BYTES));
    }

    @Transactional(readOnly = true)
    public User get(UUID userId) {
        return find(userId);
    }

    @Transactional(readOnly = true)
    public Optional<byte[]> avatar(String name) {
        return AVATAR_NAME.matcher(name).matches() ? storage.read(AVATARS + name) : Optional.empty();
    }

    public User update(UUID userId, ProfileUpdate update) {
        LocalDate today = LocalDate.now(clock.withZone(DAKAR));
        LocalDate birthDate = update.birthDate();
        if (birthDate != null && (!birthDate.isBefore(today) || birthDate.isBefore(OLDEST_BIRTH_DATE))) {
            throw badRequest(INVALID_BIRTH_DATE, "Vérifiez la date de naissance.");
        }
        if (!locales().contains(update.locale())) {
            throw badRequest(UNSUPPORTED_LOCALE, "Cette langue n'est pas proposée.");
        }
        User user = find(userId);
        user.updateProfile(
                update.firstName(), update.lastName(), update.address(), update.city(), birthDate, update.locale());
        return user;
    }

    /** SEC-06 : le fichier est renommé avec un identifiant tiré au sort. */
    public User changePhoto(UUID userId, byte[] content) {
        User user = find(userId);
        PhotoProcessor.Photo photo = photos.process(content);
        String key = AVATARS + UUID.randomUUID() + "." + photo.type().extension();
        storage.store(key, photo.content());
        afterTransaction(TransactionSynchronization.STATUS_ROLLED_BACK, () -> storage.delete(key));
        replaceAvatar(user, storage.publicUrl(key));
        return user;
    }

    public User removePhoto(UUID userId) {
        User user = find(userId);
        replaceAvatar(user, null);
        return user;
    }

    private void replaceAvatar(User user, String url) {
        String previous = user.getAvatarUrl();
        user.changeAvatar(url);
        if (previous != null) {
            String key = AVATARS + previous.substring(previous.lastIndexOf('/') + 1);
            afterTransaction(TransactionSynchronization.STATUS_COMMITTED, () -> storage.delete(key));
        }
    }

    /** Le disque ne suit pas les transactions : on agit une fois leur issue connue. */
    private static void afterTransaction(int outcome, Runnable action) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == outcome) {
                    action.run();
                }
            }
        });
    }

    private List<String> locales() {
        return settings.getStringList(LOCALES);
    }

    private User find(UUID userId) {
        return users.findById(userId)
                .filter(User::canSignIn)
                .orElseThrow(
                        () -> new ApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "Reconnectez-vous."));
    }

    private static ApiException badRequest(String code, String detail) {
        return new ApiException(HttpStatus.BAD_REQUEST, code, detail);
    }
}
