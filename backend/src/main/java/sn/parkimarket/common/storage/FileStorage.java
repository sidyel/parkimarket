package sn.parkimarket.common.storage;

import java.time.Duration;

/**
 * Stockage des images et des documents (cahier des charges 12) : Cloudinary en production, disque en
 * développement et en test. La base ne garde que l'identifiant rendu par {@link #upload}, jamais une
 * adresse. Les noms sont tirés au sort, jamais choisis par l'utilisateur (SEC-06).
 */
public interface FileStorage {

    /**
     * @param folder dossier sous la racine, voir {@link Folders}
     * @param content fichier déjà contrôlé
     * @return identifiant du fichier
     */
    String upload(String folder, byte[] content, FileType type, Visibility visibility);

    /**
     * Image publique à la largeur voulue, lue par le serveur lui-même (image de partage, SEO-04, MKT-13).
     *
     * @return vide si le fichier n'existe pas
     */
    java.util.Optional<byte[]> publicImage(String id, int width);

    /** Contenu d'un fichier privé. L'appelant a contrôlé les droits. */
    byte[] download(String id, FileType type, Duration linkValidity);

    void delete(String id, FileType type, Visibility visibility);

    /**
     * Adresse d'une image à la largeur voulue. Pour une image privée, elle est signée : elle n'est
     * remise qu'aux personnes autorisées.
     */
    String imageUrl(String id, int width, Visibility visibility);
}
