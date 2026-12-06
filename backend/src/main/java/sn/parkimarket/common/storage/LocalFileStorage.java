package sn.parkimarket.common.storage;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/** Fichiers sur disque, pour le développement et les tests. */
@Component
@ConditionalOnProperty(name = "app.storage.provider", havingValue = "local")
class LocalFileStorage implements FileStorage {

    private static final Pattern KEY = Pattern.compile("[a-z]+/[0-9a-f-]{36}\\.[a-z]{3,4}");

    private final Path root;

    LocalFileStorage(@Value("${app.storage.local-path}") Path root) {
        this.root = root;
    }

    @Override
    public void store(String key, byte[] content) {
        Path file = resolve(key);
        try {
            Files.createDirectories(file.getParent());
            Files.write(file, content);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public Optional<byte[]> read(String key) {
        try {
            return Optional.of(Files.readAllBytes(resolve(key)));
        } catch (NoSuchFileException ex) {
            return Optional.empty();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** Les photos de profil sont les seuls fichiers publics pour l'instant. */
    @Override
    public String publicUrl(String key) {
        return "/api/v1/public/" + key;
    }

    private Path resolve(String key) {
        if (!KEY.matcher(key).matches()) {
            throw new IllegalArgumentException("Clé de fichier refusée");
        }
        return root.resolve(key);
    }
}
