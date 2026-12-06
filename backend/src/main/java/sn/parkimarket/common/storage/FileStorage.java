package sn.parkimarket.common.storage;

import java.util.Optional;

/**
 * Stockage des fichiers (cahier des charges 12). Les clés sont de la forme
 * {@code dossier/uuid.extension}, jamais un nom choisi par l'utilisateur (SEC-06).
 */
public interface FileStorage {

    void store(String key, byte[] content);

    Optional<byte[]> read(String key);

    void delete(String key);

    /** Adresse d'un fichier public. Les documents privés auront des adresses signées (SEC-06). */
    String publicUrl(String key);
}
