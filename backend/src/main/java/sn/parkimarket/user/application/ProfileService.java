package sn.parkimarket.user.application;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.common.error.ApiException;
import sn.parkimarket.common.error.ErrorCode;
import sn.parkimarket.common.image.ImageSanitizer;
import sn.parkimarket.common.storage.FileStorage;
import sn.parkimarket.common.storage.FileType;
import sn.parkimarket.common.storage.Folders;
import sn.parkimarket.common.storage.Uploads;
import sn.parkimarket.common.storage.Visibility;
import sn.parkimarket.user.domain.User;
import sn.parkimarket.user.infrastructure.UserRepository;

/** F-CLI-04 : profil du compte connecté. */
@Service
@RequiredArgsConstructor
@Transactional
public class ProfileService {

    public static final String INVALID_BIRTH_DATE = "INVALID_BIRTH_DATE";
    public static final String UNSUPPORTED_LOCALE = "UNSUPPORTED_LOCALE";
    static final String LOCALES = "profile.locales";
    static final String MAX_BYTES = "files.photo.max_bytes";
    static final String MAX_PIXELS = "files.photo.max_pixels";
    static final String MAX_SIDE = "files.avatar.max_side";
    private static final ZoneId DAKAR = ZoneId.of("Africa/Dakar");
    private static final LocalDate OLDEST_BIRTH_DATE = LocalDate.of(1900, 1, 1);

    private final UserRepository users;
    private final SettingService settings;
    private final ImageSanitizer sanitizer;
    private final FileStorage storage;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ProfileOptions options() {
        return new ProfileOptions(locales(), settings.getInt(MAX_BYTES));
    }

    @Transactional(readOnly = true)
    public User get(UUID userId) {
        return find(userId);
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

    /** SEC-06 : contrôlé puis renommé. La photo est privée (décision du 14/12/2026). */
    public User changePhoto(UUID userId, byte[] content) {
        User user = find(userId);
        ImageSanitizer.Photo photo = sanitizer.process(
                content,
                new ImageSanitizer.Limits(
                        settings.getInt(MAX_BYTES), settings.getInt(MAX_PIXELS), settings.getInt(MAX_SIDE)));
        FileType type = FileType.valueOf(photo.type().name());
        String id = storage.upload(Folders.AVATARS, photo.content(), type, Visibility.PRIVATE);
        Uploads.afterRollback(() -> storage.delete(id, type, Visibility.PRIVATE));
        replaceAvatar(user, id, type);
        return user;
    }

    public User removePhoto(UUID userId) {
        User user = find(userId);
        replaceAvatar(user, null, null);
        return user;
    }

    private void replaceAvatar(User user, String id, FileType type) {
        String previous = user.getAvatarPublicId();
        user.changeAvatar(id);
        if (previous != null) {
            // Les deux extensions possibles : la base ne garde pas le format de l'original.
            Uploads.afterCommit(() -> {
                storage.delete(previous, FileType.JPEG, Visibility.PRIVATE);
                storage.delete(previous, FileType.PNG, Visibility.PRIVATE);
            });
        }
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
