package sn.parkimarket.common.storage;

import java.util.UUID;
import java.util.regex.Pattern;

/** Arborescence des fichiers, identique chez Cloudinary et sur disque. */
public final class Folders {

    static final String ROOT = "parkimarket/";

    private static final String UUID_PATTERN = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";
    private static final Pattern ID = Pattern.compile(ROOT
            + "(?:avatars|etablissements/" + UUID_PATTERN
            + "|vehicules/" + UUID_PATTERN
            + "|documents/etablissements/" + UUID_PATTERN
            + "|documents/vehicules/" + UUID_PATTERN
            + "|documents/identite/" + UUID_PATTERN
            + "|documents/reglements/" + UUID_PATTERN
            + "|documents/messages/" + UUID_PATTERN
            + "|etats-des-lieux/" + UUID_PATTERN
            + "|litiges/" + UUID_PATTERN + ")/" + UUID_PATTERN);

    public static final String AVATARS = "avatars";

    private Folders() {}

    public static String establishment(UUID parkingId) {
        return "etablissements/" + parkingId;
    }

    public static String establishmentDocuments(UUID parkingId) {
        return "documents/etablissements/" + parkingId;
    }

    /** Pièces d'identité et permis d'un client (F-CLI-05) : privées. */
    public static String identity(UUID userId) {
        return "documents/identite/" + userId;
    }

    /** Justificatifs des règlements avec un propriétaire (F-ADM-33) : privés. */
    public static String settlementDocuments(UUID ownerId) {
        return "documents/reglements/" + ownerId;
    }

    /** Pièces jointes d'une conversation (F-CLI-52) : privées. */
    public static String messages(UUID conversationId) {
        return "documents/messages/" + conversationId;
    }

    /** Photos des états des lieux d'une location (F-PRO-32) : privées. */
    public static String inspections(UUID reservationId) {
        return "etats-des-lieux/" + reservationId;
    }

    /** Pièces jointes d'un litige de location (F-CLI-54) : privées. */
    public static String disputes(UUID reservationId) {
        return "litiges/" + reservationId;
    }

    public static String vehicle(UUID vehicleId) {
        return "vehicules/" + vehicleId;
    }

    public static String vehicleDocuments(UUID vehicleId) {
        return "documents/vehicules/" + vehicleId;
    }

    static String newId(String folder) {
        return requireValid(ROOT + folder + "/" + UUID.randomUUID());
    }

    static boolean isValid(String id) {
        return id != null && ID.matcher(id).matches();
    }

    static String requireValid(String id) {
        if (!isValid(id)) {
            throw new IllegalArgumentException("Identifiant de fichier refusé");
        }
        return id;
    }
}
